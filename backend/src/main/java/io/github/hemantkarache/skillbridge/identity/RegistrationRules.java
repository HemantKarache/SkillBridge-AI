package io.github.hemantkarache.skillbridge.identity;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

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
		String key = Account.normalizeEmail(email);
		if (key.indexOf('@') > 64 || !EMAIL.matcher(key).matches()) {
			throw new IllegalArgumentException("Enter a valid email address");
		}
		return key;
	}

	static void validatePassword(String password) {
		if (password == null || password.isBlank()) {
			throw new IllegalArgumentException("Password is required");
		}
		int length = password.codePointCount(0, password.length());
		if (length < MIN_PASSWORD_LENGTH || length > MAX_PASSWORD_LENGTH) {
			throw new IllegalArgumentException("Password must contain 15 to 128 characters");
		}
		// Reject unpaired surrogates before UTF-8 encoding can replace them.
		if (!StandardCharsets.UTF_8.newEncoder().canEncode(password)) {
			throw new IllegalArgumentException("Invalid password text");
		}
	}
}
