package io.github.hemantkarache.skillbridge.identity;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CsrfController {

	@GetMapping(path = "/api/csrf", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<TokenResponse> csrf(CsrfToken token) {
		return ResponseEntity.ok()
				.cacheControl(CacheControl.noStore())
				.body(new TokenResponse(token.getHeaderName(), token.getToken()));
	}

	public record TokenResponse(String headerName, String token) {
		@Override
		public String toString() {
			return "TokenResponse[redacted]";
		}
	}
}
