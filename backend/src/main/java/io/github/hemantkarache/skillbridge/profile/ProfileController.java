package io.github.hemantkarache.skillbridge.profile;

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
@RequestMapping(path = "/api/me/profile", produces = MediaType.APPLICATION_JSON_VALUE)
public class ProfileController {

	private final ProfileService profiles;

	public ProfileController(ProfileService profiles) {
		this.profiles = profiles;
	}

	@GetMapping
	public ResponseEntity<ProfileView> read(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request) {
		long studentId = owner(student, request);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.read(studentId));
	}

	@PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ProfileView> update(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request, @RequestBody Map<String, Object> fields) {
		long studentId = owner(student, request);
		ProfileUpdate update = new ProfileUpdate(fields);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.update(studentId, update));
	}

	private static long owner(StudentPrincipal student, HttpServletRequest request) {
		if (student == null) {
			throw new ProfileException(ProfileException.Code.PROFILE_NOT_FOUND);
		}
		if (request.getQueryString() != null) {
			throw new ProfileException(ProfileException.Code.INVALID_REQUEST);
		}
		return student.studentId();
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<?> malformed() {
		return error(HttpStatus.BAD_REQUEST, ProfileException.Code.INVALID_REQUEST);
	}

	@ExceptionHandler(ProfileException.class)
	ResponseEntity<?> rejected(ProfileException failure) {
		HttpStatus status = switch (failure.code()) {
			case PROFILE_CONFLICT -> HttpStatus.CONFLICT;
			case PROFILE_NOT_FOUND -> HttpStatus.NOT_FOUND;
			case INVALID_REQUEST, INVALID_REVISION, INVALID_EDUCATION, INVALID_SKILLS -> HttpStatus.BAD_REQUEST;
		};
		return error(status, failure.code());
	}

	private static ResponseEntity<?> error(HttpStatus status, ProfileException.Code code) {
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(Map.of("code", code.name()));
	}
}
