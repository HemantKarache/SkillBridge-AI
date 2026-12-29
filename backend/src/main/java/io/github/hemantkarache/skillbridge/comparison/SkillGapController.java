package io.github.hemantkarache.skillbridge.comparison;

import java.util.Map;

import io.github.hemantkarache.skillbridge.identity.StudentPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SkillGapController {

	private final ComparisonService comparisons;

	SkillGapController(ComparisonService comparisons) {
		this.comparisons = comparisons;
	}

	@GetMapping(path = "/api/me/skill-gap", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<?> read(@AuthenticationPrincipal StudentPrincipal student, HttpServletRequest request) {
		if (student == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore())
					.body(Map.of("code", "AUTHENTICATION_REQUIRED"));
		}
		if (request.getQueryString() != null) {
			return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
					.body(Map.of("code", "INVALID_REQUEST"));
		}
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(comparisons.compare(student.studentId()));
	}
}
