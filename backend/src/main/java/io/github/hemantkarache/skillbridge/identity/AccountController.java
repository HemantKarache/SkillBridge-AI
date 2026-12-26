package io.github.hemantkarache.skillbridge.identity;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountController {

	private final StudentRegistrationService registration;

	public AccountController(StudentRegistrationService registration) {
		this.registration = registration;
	}

	@PostMapping(path = "/api/accounts", consumes = MediaType.APPLICATION_JSON_VALUE,
			produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<AccountCreated> register(@RequestBody RegistrationRequest request) {
		long id = registration.register(request.email(), request.password());
		return ResponseEntity.status(HttpStatus.CREATED)
				.cacheControl(CacheControl.noStore())
				.body(new AccountCreated(id));
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<RegistrationError> unreadableRequest() {
		return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
	}

	@ExceptionHandler(InvalidRegistrationException.class)
	ResponseEntity<RegistrationError> invalidInput(InvalidRegistrationException failure) {
		return error(HttpStatus.BAD_REQUEST, failure.code().name());
	}

	@ExceptionHandler(DuplicateEmailException.class)
	ResponseEntity<RegistrationError> duplicateEmail() {
		return error(HttpStatus.CONFLICT, "REGISTRATION_CONFLICT");
	}

	private ResponseEntity<RegistrationError> error(HttpStatus status, String code) {
		return ResponseEntity.status(status)
				.cacheControl(CacheControl.noStore())
				.body(new RegistrationError(code));
	}

	public record AccountCreated(long studentId) {}

	public record RegistrationError(String code) {}
}
