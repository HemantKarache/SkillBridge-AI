package io.github.hemantkarache.skillbridge.jobs;

import java.util.Map;

import io.github.hemantkarache.skillbridge.identity.StudentPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JobSuggestionsController {

	@PostMapping(path = "/api/me/job/suggestions", consumes = MediaType.APPLICATION_JSON_VALUE,
			produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<?> suggest(@AuthenticationPrincipal StudentPrincipal student,
			HttpServletRequest request, @RequestBody Map<String, Object> fields) {
		if (student == null) {
			return ResponseEntity.status(401).cacheControl(CacheControl.noStore())
					.body(Map.of("code", "AUTHENTICATION_REQUIRED"));
		}
		if (request.getQueryString() != null || fields.size() != 1
				|| !(fields.get("description") instanceof String description)) {
			return malformed();
		}
		if (!JobDescription.valid(description)) {
			return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
					.body(Map.of("code", "INVALID_DESCRIPTION"));
		}
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(Map.of("skills", JobSkillFinder.find(description)));
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<?> malformed() {
		return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
				.body(Map.of("code", "INVALID_REQUEST"));
	}
}
