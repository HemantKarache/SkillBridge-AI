package io.github.hemantkarache.skillbridge.jobs;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.hemantkarache.skillbridge.catalogue.SkillName;

import static io.github.hemantkarache.skillbridge.jobs.JobException.Code.*;

final class JobUpdate {

	private static final Set<String> FIELDS = Set.of("description", "skills", "jobRev");
	private static final Set<String> SKILL_FIELDS = Set.of("name", "importance");

	record Skill(String name, String importance) {
	}

	private final String description;
	private final Map<String, Skill> skills;
	private final long jobRev;

	JobUpdate(Map<String, Object> fields) {
		if (!FIELDS.equals(fields.keySet())) {
			throw new JobException(INVALID_REQUEST);
		}
		jobRev = switch (fields.get("jobRev")) {
			case Integer n when n >= 0 -> n.longValue();
			case Long n when n >= 0 -> n;
			case null, default -> throw new JobException(INVALID_REVISION);
		};
		if (!(fields.get("description") instanceof String text) || !JobDescription.valid(text)) {
			throw new JobException(INVALID_DESCRIPTION);
		}
		description = text;
		skills = requirements(fields.get("skills"));
	}

	private static Map<String, Skill> requirements(Object value) {
		if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > 100) {
			throw new JobException(INVALID_REQUIREMENTS);
		}
		Map<String, Skill> distinct = new HashMap<>();
		for (Object item : list) {
			if (!(item instanceof Map<?, ?> row) || !SKILL_FIELDS.equals(row.keySet())
					|| !(row.get("name") instanceof String name)
					|| !(row.get("importance") instanceof String category)
					|| !(category.equals("REQUIRED") || category.equals("PREFERRED"))) {
				throw new JobException(INVALID_REQUIREMENTS);
			}
			SkillName skill;
			try {
				skill = new SkillName(name);
			} catch (IllegalArgumentException invalid) {
				throw new JobException(INVALID_REQUIREMENTS);
			}
			String entered = skill.getEnteredName();
			if (entered.codePoints().anyMatch(c -> Character.isISOControl(c)
					|| Character.getType(c) == Character.SURROGATE)
					|| entered.codePoints().allMatch(c -> Character.getType(c) == Character.FORMAT
							|| Character.isWhitespace(c) || Character.isSpaceChar(c))) {
				throw new JobException(INVALID_REQUIREMENTS);
			}
			Skill existing = distinct.putIfAbsent(skill.getKey(), new Skill(entered, category));
			if (existing != null && !existing.importance().equals(category)) {
				throw new JobException(CONFLICTING_IMPORTANCE);
			}
		}
		return Map.copyOf(distinct);
	}

	String description() {
		return description;
	}

	Map<String, Skill> skills() {
		return skills;
	}

	long jobRev() {
		return jobRev;
	}
}
