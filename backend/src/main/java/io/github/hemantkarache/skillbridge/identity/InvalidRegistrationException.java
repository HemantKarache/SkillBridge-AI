package io.github.hemantkarache.skillbridge.identity;

/** Distinguish rejected user input from programming or persistence errors. */
final class InvalidRegistrationException extends IllegalArgumentException {

	enum Code { INVALID_EMAIL, INVALID_PASSWORD }

	private final Code code;

	InvalidRegistrationException(Code code, String message) {
		super(message);
		this.code = code;
	}

	Code code() {
		return code;
	}
}
