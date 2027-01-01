package io.github.hemantkarache.skillbridge.planning;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import io.github.hemantkarache.skillbridge.catalogue.ExerciseRelease;
import io.github.hemantkarache.skillbridge.identity.StudentPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.NestedRuntimeException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static io.github.hemantkarache.skillbridge.planning.StudyPlanException.Code.*;

@RestController
@RequestMapping(path = "/api/me/plan", produces = MediaType.APPLICATION_JSON_VALUE)
public class StudyPlanController {

	private static final Logger log = LoggerFactory.getLogger(StudyPlanController.class);

	record Current(StudyPlanView plan) {}
	record Proposal(String previewId, StudyPlanView plan, List<String> deferred, List<StudySchedule.Move> moves) {
		@Override
		public String toString() {
			return "Proposal[redacted]";
		}
	}
	record Receipt(String taskId, Instant completedAt, int minutesUsed) {}

	private final StudyPlanService plans;
	private final PlanPreviews previews;
	private final ExerciseRelease release;

	StudyPlanController(StudyPlanService plans, PlanPreviews previews, ExerciseRelease release) {
		this.plans = plans;
		this.previews = previews;
		this.release = release;
	}

	@GetMapping
	public ResponseEntity<Current> read(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request) {
		var plan = plans.current(owner(student, request));
		return ok(new Current(plan.orElse(null)));
	}

	@PostMapping(path = "/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<?> preview(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request, @RequestBody Map<String, Object> body) {
		long id = owner(student, request);
		try {
			var draft = StudyPlanRequest.preview(body, release.catalogue().published().size());
			var result = plans.preview(id, draft.goal(), draft.deferred());
			var view = StudyPlanView.preview(result);
			var previewId = previews.remember(result.approval());
			return ok(new Proposal(previewId, view, draft.deferred().stream().sorted().toList(), result.moves()));
		} catch (StudyPlanException | StudyGoalException | InvalidStudyGoal
				| StudyPlanScheduler.InvalidDeferral | ExerciseRelease.Unavailable expected) {
			throw expected; // Keep the existing validation, conflict and catalogue responses.
		} catch (RuntimeException failure) {
			// A repository proxy can wrap a missing archive. Let MVC resolve the existing 503 handler.
			if (failure instanceof NestedRuntimeException nested && nested.contains(ExerciseRelease.Unavailable.class)) {
				throw failure;
			}
			return previewFailure(failure);
		}
	}

	private static ResponseEntity<?> previewFailure(RuntimeException failure) {
		// A support reference cannot be used as a preview ID. Never log student data or exception messages.
		String reference = "PRV-" + UUID.randomUUID().toString().substring(24);
		var cause = NestedExceptionUtils.getMostSpecificCause(failure);
		String frames = Arrays.stream(failure.getStackTrace())
				.filter(frame -> frame.getClassName().startsWith("io.github.hemantkarache.skillbridge."))
				.limit(5).map(StackTraceElement::toString).collect(Collectors.joining(" <- "));
		log.error("Plan preview failed reference={} type={} cause={} frames={}", reference,
				failure.getClass().getName(), cause.getClass().getName(), frames);
		return ResponseEntity.internalServerError().cacheControl(CacheControl.noStore())
				.body(Map.of("code", "PREVIEW_FAILED", "reference", reference));
	}

	@PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Current> approve(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request, @RequestBody Map<String, Object> body) {
		long id = owner(student, request);
		var approval = previews.find(StudyPlanRequest.previewId(body), id);
		var result = plans.approveAndRead(id, approval);
		HttpStatus status = approval.planRev() == 0 ? HttpStatus.CREATED : HttpStatus.OK;
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(new Current(result));
	}

	@PutMapping(path = "/tasks/{taskId}/completion", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Receipt> complete(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request, @PathVariable("taskId") String key, @RequestBody Map<String, Object> body) {
		long id = owner(student, request);
		if (!body.isEmpty()) {
			throw new StudyPlanException(INVALID_REQUEST);
		}
		if (key.length() > 96 || !key.matches("[a-z][a-z0-9]*(-[a-z0-9]+)*")) {
			throw new StudyPlanException(TASK_NOT_FOUND);
		}
		var receipt = plans.complete(id, key);
		return ok(new Receipt(key, receipt.completedAt(), receipt.minutesUsed()));
	}

	private static long owner(StudentPrincipal student, HttpServletRequest request) {
		if (student == null) {
			throw new StudyPlanException(ACCOUNT_NOT_FOUND);
		}
		if (request.getQueryString() != null) {
			throw new StudyPlanException(INVALID_REQUEST);
		}
		return student.studentId();
	}

	private static <T> ResponseEntity<T> ok(T body) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<?> malformed() {
		return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
	}

	@ExceptionHandler(StudyPlanScheduler.InvalidDeferral.class)
	ResponseEntity<?> deferred() {
		return error(HttpStatus.BAD_REQUEST, "INVALID_DEFERRAL");
	}

	@ExceptionHandler(InvalidStudyGoal.class)
	ResponseEntity<?> invalidGoal(InvalidStudyGoal failure) {
		return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
				.body(Map.of("code", "INVALID_GOAL", "fields", failure.fields()));
	}

	@ExceptionHandler(StudyGoalException.class)
	ResponseEntity<?> invalidFields(StudyGoalException failure) {
		return error(HttpStatus.BAD_REQUEST, failure.code().name());
	}

	@ExceptionHandler(ExerciseRelease.Unavailable.class)
	ResponseEntity<?> catalogueUnavailable(ExerciseRelease.Unavailable failure) {
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
				.body(Map.of("code", "CATALOGUE_UNAVAILABLE", "blockedExercises", failure.blockedExercises()));
	}

	@ExceptionHandler(StudyPlanException.class)
	ResponseEntity<?> rejected(StudyPlanException failure) {
		var status = switch (failure.code()) {
			case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
			case GOAL_REQUIRED, JOB_REVIEW_REQUIRED, PLAN_CONFLICT -> HttpStatus.CONFLICT;
			case ACCOUNT_NOT_FOUND, TASK_NOT_FOUND -> HttpStatus.NOT_FOUND;
		};
		return error(status, failure.code().name());
	}

	private static ResponseEntity<?> error(HttpStatus status, String code) {
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(Map.of("code", code));
	}
}
