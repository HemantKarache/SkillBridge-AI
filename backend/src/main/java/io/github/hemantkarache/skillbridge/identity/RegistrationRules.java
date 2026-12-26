package io.github.hemantkarache.skillbridge.identity;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static io.github.hemantkarache.skillbridge.identity.InvalidRegistrationException.Code.INVALID_EMAIL;
import static io.github.hemantkarache.skillbridge.identity.InvalidRegistrationException.Code.INVALID_PASSWORD;

final class RegistrationRules {

	private static final int MIN_PASSWORD_LENGTH = 15;
	private static final int MAX_PASSWORD_LENGTH = 128;

	// Unquoted local parts and dotted DNS names, after Account has lowercased the input.
	private static final String ATOM = "[a-z0-9!#$%&'*+/=?^_`{|}~-]+";
	private static final String LABEL = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
	private static final Pattern EMAIL = Pattern.compile(
			ATOM + "(?:[.]" + ATOM + ")*@" + LABEL + "(?:[.]" + LABEL + ")+");

	private RegistrationRules() {
	}

	static String emailKey(String email) {
		String key;
		try {
			key = Account.normalizeEmail(email);
		} catch (IllegalArgumentException invalid) {
			throw new InvalidRegistrationException(INVALID_EMAIL, invalid.getMessage());
		}
		if (key.indexOf('@') > 64 || !EMAIL.matcher(key).matches()) {
			throw new InvalidRegistrationException(INVALID_EMAIL, "Enter a valid email address");
		}
		return key;
	}

	static void validatePassword(String password) {
		if (password == null || password.isBlank()) {
			throw new InvalidRegistrationException(INVALID_PASSWORD, "Password is required");
		}
		int length = password.codePointCount(0, password.length());
		if (length < MIN_PASSWORD_LENGTH || length > MAX_PASSWORD_LENGTH) {
			throw new InvalidRegistrationException(INVALID_PASSWORD,
					"Password must contain 15 to 128 characters");
		}
		// Reject unpaired surrogates before UTF-8 encoding can replace them.
		if (!StandardCharsets.UTF_8.newEncoder().canEncode(password)) {
			throw new InvalidRegistrationException(INVALID_PASSWORD, "Invalid password text");
		}
	}
}
