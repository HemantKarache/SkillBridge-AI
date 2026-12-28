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

	private static final int MAX_LENGTH = 20_000;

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
		if (!valid(description)) {
			return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
					.body(Map.of("code", "INVALID_DESCRIPTION"));
		}
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(Map.of("skills", JobSkillFinder.find(description)));
	}

	private static boolean valid(String text) {
		if (text.codePointCount(0, text.length()) > MAX_LENGTH) {
			return false;
		}
		boolean content = false;
		for (int i = 0; i < text.length();) {
			int c = text.codePointAt(i);
			i += Character.charCount(c);
			if (c == '\t' || c == '\n' || c == '\r') {
				continue;
			}
			if (Character.isISOControl(c) || Character.getType(c) == Character.SURROGATE) {
				return false;
			}
			if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)
					&& Character.getType(c) != Character.FORMAT) {
				content = true;
			}
		}
		return content;
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<?> malformed() {
		return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
				.body(Map.of("code", "INVALID_REQUEST"));
	}
}
