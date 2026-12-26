package io.github.hemantkarache.skillbridge.identity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RegistrationRulesTest {

	@Test
	void normalisesEmailAndPreservesThePlusTag() {
		assertEquals("first.last+course@uni.example.test",
				RegistrationRules.emailKey("  First.Last+Course@Uni.Example.TEST  "));
	}

	@Test
	void requiresAnEmail() {
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.emailKey(null));
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.emailKey("  "));
	}

	@ParameterizedTest
	@ValueSource(strings = { "missing-at", "a@@b.test", "a b@uni.test", ".a@uni.test",
			"a..b@uni.test", "a@-uni.test", "a@uni", "a@uni.test." })
	void rejectsMalformedAddresses(String email) {
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.emailKey(email));
	}

	@Test
	void checksTheLocalPartAndTheWholeAddress() {
		String local = "a".repeat(64);
		String longest = local + "@" + "b".repeat(63) + "." + "c".repeat(62) + "." + "d".repeat(62);
		assertEquals(254, longest.length());
		assertEquals(longest, RegistrationRules.emailKey(longest));
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.emailKey(longest + "d"));
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.emailKey(local + "a@uni.test"));
	}

	@Test
	void rejectsMissingOrBlankPasswords() {
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.validatePassword(null));
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.validatePassword(" ".repeat(20)));
	}

	@Test
	void countsUnicodeCodePointsAtBothPasswordLimits() {
		String symbol = Character.toString(0x1F331);
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.validatePassword(symbol.repeat(14)));
		assertDoesNotThrow(() -> RegistrationRules.validatePassword(symbol.repeat(15)));
		assertDoesNotThrow(() -> RegistrationRules.validatePassword(symbol.repeat(128)));
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.validatePassword(symbol.repeat(129)));
	}

	@Test
	void rejectsMalformedUnicode() {
		String input = "Sample passphrase " + Character.MIN_HIGH_SURROGATE;
		assertThrows(IllegalArgumentException.class, () -> RegistrationRules.validatePassword(input));
	}
}
