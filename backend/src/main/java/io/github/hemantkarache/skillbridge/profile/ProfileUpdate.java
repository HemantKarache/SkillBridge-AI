package io.github.hemantkarache.skillbridge.profile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.hemantkarache.skillbridge.catalogue.SkillName;

import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.INVALID_EDUCATION;
import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.INVALID_REQUEST;
import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.INVALID_REVISION;
import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.INVALID_SKILLS;

/** A complete, validated replacement. Missing fields must never silently clear data. */
public final class ProfileUpdate {

	private static final Set<String> FIELDS = Set.of("profileRev", "education", "skills");
	private static final int MAX_EDUCATION_LENGTH = 400;
	private static final int MAX_SKILLS = 100;

	private final long profileRev;
	private final String education;
	private final Map<String, SkillName> skills;

	public ProfileUpdate(Map<String, Object> fields) {
		if (fields == null || !FIELDS.equals(fields.keySet())) {
			throw new ProfileException(INVALID_REQUEST);
		}
		// Reject fractions and strings before any conversion can truncate the revision.
		this.profileRev = switch (fields.get("profileRev")) {
			case Integer number when number >= 0 -> number.longValue();
			case Long number when number >= 0 -> number;
			case null, default -> throw new ProfileException(INVALID_REVISION);
		};
		this.education = educationSummary(fields.get("education"));
		this.skills = distinctSkills(fields.get("skills"));
	}

	private static String educationSummary(Object value) {
		if (value == null) {
			return null;
		}
		if (!(value instanceof String text)) {
			throw new ProfileException(INVALID_EDUCATION);
		}
		String summary = text.strip();
		if (summary.codePointCount(0, summary.length()) > MAX_EDUCATION_LENGTH || invalidText(summary)) {
			throw new ProfileException(INVALID_EDUCATION);
		}
		return summary.isEmpty() ? null : summary;
	}

	private static Map<String, SkillName> distinctSkills(Object value) {
		if (!(value instanceof List<?> names) || names.size() > MAX_SKILLS) {
			throw new ProfileException(INVALID_SKILLS);
		}
		Map<String, SkillName> distinct = new HashMap<>();
		for (Object item : names) {
			if (!(item instanceof String text)) {
				throw new ProfileException(INVALID_SKILLS);
			}
			SkillName name;
			try {
				name = new SkillName(text);
			} catch (IllegalArgumentException invalid) {
				throw new ProfileException(INVALID_SKILLS);
			}
			if (invalidText(name.getEnteredName())) {
				throw new ProfileException(INVALID_SKILLS);
			}
			distinct.putIfAbsent(name.getKey(), name);
		}
		return Map.copyOf(distinct);
	}

	private static boolean invalidText(String text) {
		return text.codePoints().anyMatch(c -> Character.isISOControl(c) || Character.getType(c) == Character.SURROGATE);
	}

	long profileRev() {
		return profileRev;
	}

	String education() {
		return education;
	}

	Map<String, SkillName> skills() {
		return skills;
	}
}
