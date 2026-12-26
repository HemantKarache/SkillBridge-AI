package io.github.hemantkarache.skillbridge.identity;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonCreator;

/** Only the two client-supplied strings belong in a registration request. */
public final class RegistrationRequest {

	private final String email;
	private final String password;

	// Check JSON types before Jackson can coerce a numeric password into a string.
	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	public RegistrationRequest(Map<String, Object> fields) {
		if (fields == null || fields.size() != 2
				|| !(fields.get("email") instanceof String address)
				|| !(fields.get("password") instanceof String secret)) {
			throw new IllegalArgumentException("Expected an email and password as strings");
		}
		this.email = address;
		this.password = secret;
	}

	String email() {
		return email;
	}

	String password() {
		return password;
	}

	@Override
	public String toString() {
		return "RegistrationRequest[redacted]";
	}
}
