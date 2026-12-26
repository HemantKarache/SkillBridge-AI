package io.github.hemantkarache.skillbridge.identity;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = SessionController.PATH, produces = MediaType.APPLICATION_JSON_VALUE)
public class SessionController {

	static final String PATH = "/api/session";
	static final String CHALLENGE = "Session realm=\"SkillBridge\"";

	private final AuthenticationManager manager;
	private final SessionAuthenticationStrategy loginStrategy;
	private final SecurityContextRepository contexts;

	public SessionController(AuthenticationManager manager, SessionAuthenticationStrategy loginStrategy,
			SecurityContextRepository contexts) {
		this.manager = manager;
		this.loginStrategy = loginStrategy;
		this.contexts = contexts;
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<?> login(@RequestBody CredentialsRequest credentials,
			HttpServletRequest request, HttpServletResponse response) {
		if (request.getUserPrincipal() != null) {
			return error(HttpStatus.CONFLICT, "ALREADY_SIGNED_IN");
		}

		String emailKey = RegistrationRules.emailKey(credentials.email());
		RegistrationRules.validatePassword(credentials.password());
		Authentication verified = manager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(emailKey, credentials.password()));
		StudentPrincipal student = (StudentPrincipal) verified.getPrincipal();

		// A JSON controller performs the same session transitions as a login filter.
		loginStrategy.onAuthentication(verified, request, response);
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(verified);
		SecurityContextHolder.setContext(context);
		contexts.saveContext(context, request, response);
		return current(student);
	}

	@GetMapping
	public ResponseEntity<SessionInfo> current(@AuthenticationPrincipal StudentPrincipal student) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SessionInfo(student.studentId()));
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<?> malformed() {
		return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
	}

	@ExceptionHandler({InvalidRegistrationException.class, BadCredentialsException.class,
			UsernameNotFoundException.class})
	ResponseEntity<?> rejected() {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.header(HttpHeaders.WWW_AUTHENTICATE, CHALLENGE)
				.cacheControl(CacheControl.noStore())
				.body(Map.of("code", "INVALID_CREDENTIALS"));
	}

	@ExceptionHandler(AuthenticationServiceException.class)
	ResponseEntity<?> unavailable() {
		return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTHENTICATION_UNAVAILABLE");
	}

	private static ResponseEntity<?> error(HttpStatus status, String code) {
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(Map.of("code", code));
	}

	public record SessionInfo(long studentId) {}
}
