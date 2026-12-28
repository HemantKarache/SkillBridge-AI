package io.github.hemantkarache.skillbridge.jobs;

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
@RequestMapping(path = "/api/me/job", produces = MediaType.APPLICATION_JSON_VALUE)
public class JobController {

	private final JobService jobs;

	JobController(JobService jobs) {
		this.jobs = jobs;
	}

	@GetMapping
	public ResponseEntity<JobView> read(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(jobs.read(owner(student, request)));
	}

	@PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<JobView> confirm(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request, @RequestBody Map<String, Object> fields) {
		long studentId = owner(student, request);
		var update = new JobUpdate(fields);
		JobView result = jobs.confirm(studentId, update);
		HttpStatus status = update.jobRev() == 0 ? HttpStatus.CREATED : HttpStatus.OK;
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(result);
	}

	private static long owner(StudentPrincipal student, HttpServletRequest request) {
		if (student == null) {
			throw new JobException(JobException.Code.ACCOUNT_NOT_FOUND);
		}
		if (request.getQueryString() != null) {
			throw new JobException(JobException.Code.INVALID_REQUEST);
		}
		return student.studentId();
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<?> malformed() {
		return error(new JobException(JobException.Code.INVALID_REQUEST));
	}

	@ExceptionHandler(JobException.class)
	ResponseEntity<?> error(JobException failure) {
		HttpStatus status = switch (failure.code()) {
			case JOB_CONFLICT -> HttpStatus.CONFLICT;
			case ACCOUNT_NOT_FOUND -> HttpStatus.NOT_FOUND;
			default -> HttpStatus.BAD_REQUEST;
		};
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
				.body(Map.of("code", failure.code().name()));
	}
}
