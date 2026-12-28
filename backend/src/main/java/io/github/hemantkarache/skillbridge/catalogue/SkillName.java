package io.github.hemantkarache.skillbridge.catalogue;

import java.util.Locale;

/** Keeps the student's spelling separate from the key used to compare skills. */
public final class SkillName {

	private final String enteredName;
	private final String key;

	public SkillName(String input) {
		if (input == null) {
			throw new IllegalArgumentException("Skill name is required");
		}
		enteredName = trimOuterSpaces(input);
		if (enteredName.isEmpty()) {
			throw new IllegalArgumentException("Skill name is required");
		}
		if (enteredName.codePointCount(0, enteredName.length()) > 160) {
			throw new IllegalArgumentException("Skill name exceeds 160 characters");
		}

		String lower = enteredName.toLowerCase(Locale.ROOT);
		String display = SkillCatalogue.spellings().get(lower);
		key = display == null ? lower : display.toLowerCase(Locale.ROOT);
		// Lowercasing can expand Unicode text, so check the final key separately.
		if (key.codePointCount(0, key.length()) > 200) {
			throw new IllegalArgumentException("Skill key exceeds 200 characters");
		}
	}

	// Pasted names can include non-breaking spaces that String.strip() leaves intact.
	private static String trimOuterSpaces(String input) {
		int start = 0;
		int end = input.length();
		while (start < end && isSpace(input.charAt(start))) {
			start++;
		}
		while (end > start && isSpace(input.charAt(end - 1))) {
			end--;
		}
		return input.substring(start, end);
	}

	private static boolean isSpace(char value) {
		return Character.isWhitespace(value) || Character.isSpaceChar(value) || value == '\uFEFF';
	}

	public String getEnteredName() {
		return enteredName;
	}

	public String getKey() {
		return key;
	}
}
