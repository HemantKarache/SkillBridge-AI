package io.github.hemantkarache.skillbridge.identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringJUnitConfig(PasswordConfiguration.class)
class PasswordConfigurationTest {

	private static final String SAMPLE = "Fictional test phrase for SkillBridge";

	@Autowired
	private PasswordEncoder encoder;

	@Test
	void usesArgon2idAndFitsTheExistingPasswordColumn() {
		String encoded = encoder.encode(SAMPLE);
		assertTrue(encoded.startsWith("$argon2id$"), "Expected an Argon2id password hash");
		assertTrue(encoded.contains("$m=19456,t=2,p=1$"), "Unexpected Argon2id cost parameters");
		assertTrue(encoded.length() <= 255, "Hash exceeds accounts.password_hash capacity");
	}

	@Test
	void verifiesTheExactPasswordIncludingSpacesAndCase() {
		String password = " " + SAMPLE + " ";
		String encoded = encoder.encode(password);
		assertTrue(encoder.matches(password, encoded));
		assertFalse(encoder.matches(SAMPLE, encoded));
		assertFalse(encoder.matches(" fictional test phrase for SkillBridge ", encoded));
	}

	@Test
	void usesAFreshSaltForEachEncoding() {
		String first = encoder.encode(SAMPLE);
		String second = encoder.encode(SAMPLE);
		assertFalse(first.equals(second), "Expected independently salted hashes");
		assertTrue(encoder.matches(SAMPLE, first));
		assertTrue(encoder.matches(SAMPLE, second));
	}
}
