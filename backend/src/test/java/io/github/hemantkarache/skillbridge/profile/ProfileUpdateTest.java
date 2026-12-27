package io.github.hemantkarache.skillbridge.profile;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.INVALID_EDUCATION;
import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.INVALID_REQUEST;
import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.INVALID_REVISION;
import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.INVALID_SKILLS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileUpdateTest {

	@Test
	void trimsEducationAndKeepsTheFirstSpellingOfEachSkill() {
		var edit = new ProfileUpdate(fields(7L, "  BE Computer Engineering  ",
				List.of(" React.js ", "REACT", "ReactJS", "JS", "JavaScript", "C++")));
		assertEquals(7L, edit.profileRev());
		assertEquals("BE Computer Engineering", edit.education());
		assertEquals(3, edit.skills().size());
		assertEquals("React.js", edit.skills().get("react").getEnteredName());
		assertEquals("JS", edit.skills().get("javascript").getEnteredName());
		assertEquals("C++", edit.skills().get("c++").getEnteredName());
	}

	@Test
	void allowsAnExplicitlyEmptyProfile() {
		var empty = new ProfileUpdate(fields(0, null, List.of()));
		assertNull(empty.education());
		assertTrue(empty.skills().isEmpty());
		assertNull(new ProfileUpdate(fields(0, " \t ", List.of())).education());
	}

	@Test
	void requiresEveryFieldEvenForClearing() {
		for (String key : List.of("education", "skills", "profileRev")) {
			var body = fields(0, null, List.of());
			body.remove(key);
			reject(body, INVALID_REQUEST);
		}
	}

	@Test
	void rejectsOwnerAndServerManagedFields() {
		for (String key : List.of("studentId", "accountId", "skillRev", "role")) {
			var body = fields(0, null, List.of());
			body.put(key, 100);
			reject(body, INVALID_REQUEST);
		}
	}

	@Test
	void requiresANonNegativeIntegerRevisionInRange() {
		for (Object bad : new Object[] {null, -1, -1L, 0.0, "1", true, BigInteger.ONE.shiftLeft(63)}) {
			reject(fields(bad, null, List.of()), INVALID_REVISION);
		}
		long large = 1L + Integer.MAX_VALUE;
		assertEquals(large, new ProfileUpdate(fields(large, null, List.of())).profileRev());
	}

	@Test
	void countsEducationInUnicodeCodePoints() {
		String summary = "🌱".repeat(400);
		assertEquals(summary, new ProfileUpdate(fields(0, summary, List.of())).education());
		reject(fields(0, summary + "x", List.of()), INVALID_EDUCATION);
	}

	@Test
	void rejectsNonTextAndInvalidEducation() {
		for (Object bad : List.of(42, true, List.of(), "BE\nCS", "\uD800")) {
			reject(fields(0, bad, List.of()), INVALID_EDUCATION);
		}
	}

	@Test
	void requiresAnArrayOfStrings() {
		reject(fields(0, null, null), INVALID_SKILLS);
		reject(fields(0, null, "Java"), INVALID_SKILLS);
		reject(fields(0, null, List.of("Java", 42)), INVALID_SKILLS);
		reject(fields(0, null, Arrays.asList("Java", null)), INVALID_SKILLS);
	}

	@Test
	void rejectsEvenOneInvalidSkill() {
		for (String bad : List.of("   ", "x".repeat(161), "A\nB", "\uDC00", "İ".repeat(101))) {
			reject(fields(0, null, List.of("Java", bad)), INVALID_SKILLS);
		}
	}

	@Test
	void limitsTheInputBeforeMergingDuplicates() {
		var limit = new ProfileUpdate(fields(0, null, Collections.nCopies(100, "Java")));
		assertEquals(1, limit.skills().size());
		reject(fields(0, null, Collections.nCopies(101, "Java")), INVALID_SKILLS);
	}

	private static Map<String, Object> fields(Object revision, Object education, Object skills) {
		Map<String, Object> body = new HashMap<>();
		body.put("profileRev", revision);
		body.put("education", education);
		body.put("skills", skills);
		return body;
	}

	private static void reject(Map<String, Object> fields, ProfileException.Code expected) {
		assertEquals(expected, assertThrows(ProfileException.class, () -> new ProfileUpdate(fields)).code());
	}
}
