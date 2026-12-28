package io.github.hemantkarache.skillbridge.jobs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import io.github.hemantkarache.skillbridge.catalogue.SkillName;

record JobView(String description, List<Requirement> skills, long jobRev) {

	record Requirement(String name, String importance, Integer start, Integer end) {
	}

	static JobView empty() {
		return new JobView(null, List.of(), 0);
	}

	// Rebuild highlights only for retained skills. Never restore removed suggestions.
	static JobView from(String text, Map<String, JobUpdate.Skill> confirmed, long revision) {
		var remaining = new TreeMap<>(confirmed);
		List<Requirement> result = new ArrayList<>();
		for (var mention : JobSkillFinder.find(text)) {
			var skill = remaining.remove(new SkillName(mention.name()).getKey());
			if (skill != null) {
				result.add(new Requirement(skill.name(), skill.importance(), mention.start(), mention.end()));
			}
		}
		for (var skill : remaining.values()) {
			result.add(new Requirement(skill.name(), skill.importance(), null, null));
		}
		return new JobView(text, List.copyOf(result), revision);
	}
}
