package io.github.hemantkarache.skillbridge.planning;

import java.util.Map;

import io.github.hemantkarache.skillbridge.identity.StudentPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/me/goal", produces = MediaType.APPLICATION_JSON_VALUE)
public class StudyGoalController {

	private final StudyGoalService goals;

	public StudyGoalController(StudyGoalService goals) {
		this.goals = goals;
	}

	@GetMapping
	public ResponseEntity<StudyGoalView> read(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(goals.read(owner(student, request)));
	}

	@PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<StudyGoalView> save(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request, @RequestBody Map<String, Object> fields) {
		long studentId = owner(student, request);
		StudyGoalUpdate update = StudyGoalUpdate.from(fields);
		StudyGoalView saved = goals.save(studentId, update);
		HttpStatus status = update.goalRev() == 0 ? HttpStatus.CREATED : HttpStatus.OK;
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(saved);
	}

	private static long owner(StudentPrincipal student, HttpServletRequest request) {
		if (student == null) {
			throw new StudyGoalException(StudyGoalException.Code.ACCOUNT_NOT_FOUND);
		}
		if (request.getQueryString() != null) {
			throw new StudyGoalException(StudyGoalException.Code.INVALID_REQUEST);
		}
		return student.studentId();
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<?> malformed() {
		return error(HttpStatus.BAD_REQUEST, StudyGoalException.Code.INVALID_REQUEST);
	}

	@ExceptionHandler(InvalidStudyGoal.class)
	ResponseEntity<?> invalidFields(InvalidStudyGoal failure) {
		return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
				.body(Map.of("code", "INVALID_GOAL", "fields", failure.fields()));
	}

	@ExceptionHandler(StudyGoalException.class)
	ResponseEntity<?> rejected(StudyGoalException failure) {
		HttpStatus status = switch (failure.code()) {
			case GOAL_CONFLICT, PLAN_PREVIEW_REQUIRED -> HttpStatus.CONFLICT;
			case ACCOUNT_NOT_FOUND -> HttpStatus.NOT_FOUND;
			case INVALID_REQUEST, INVALID_REVISION -> HttpStatus.BAD_REQUEST;
		};
		return error(status, failure.code());
	}

	private static ResponseEntity<?> error(HttpStatus status, StudyGoalException.Code code) {
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(Map.of("code", code.name()));
	}
}
