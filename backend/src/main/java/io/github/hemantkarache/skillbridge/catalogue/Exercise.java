package io.github.hemantkarache.skillbridge.catalogue;

import java.util.HashSet;
import java.util.List;

/** A stable learning objective. Prerequisites refer to exercise keys, never list positions. */
public record Exercise(String key, String skill, String title, int minutes, String reason,
		String completionCheck, List<String> prerequisites) {

	public Exercise {
		if (key == null || key.length() > 96 || !key.matches("[a-z][a-z0-9]*(-[a-z0-9]+)*")) {
			throw new IllegalArgumentException("Invalid exercise key " + key);
		}
		if (skill == null || !SkillCatalogue.spellings().containsValue(skill)) {
			throw new IllegalArgumentException("Expected a canonical skill for " + key);
		}
		if (minutes <= 0 || minutes > 1440) {
			throw new IllegalArgumentException("Exercise must fit within one day: " + key);
		}
		if (blank(title) || blank(reason) || blank(completionCheck)) {
			throw new IllegalArgumentException("Missing exercise details for " + key);
		}
		// Both a direct reason and a reference to this title must fit plan_tasks.why_selected.
		if (tooLong(reason) || tooLong(prerequisiteReason(title))) {
			throw new IllegalArgumentException("Selection explanation too long for " + key);
		}
		prerequisites = List.copyOf(prerequisites);
		if (new HashSet<>(prerequisites).size() != prerequisites.size()) {
			throw new IllegalArgumentException("Repeated prerequisite for " + key);
		}
	}

	public String skillKey() {
		return new SkillName(skill).getKey();
	}

	public String prerequisiteReason() {
		return prerequisiteReason(title);
	}

	private static String prerequisiteReason(String title) {
		return "Needed before you can complete “" + title + "”.";
	}

	private static boolean tooLong(String explanation) {
		return explanation.codePointCount(0, explanation.length()) > 500;
	}

	private static boolean blank(String value) {
		return value == null || value.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c));
	}
}
