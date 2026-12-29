package io.github.hemantkarache.skillbridge.comparison;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.TreeMap;

import io.github.hemantkarache.skillbridge.catalogue.SkillName;
import io.github.hemantkarache.skillbridge.jobs.JobService.Requirement;

final class SkillMatcher {

	private SkillMatcher() {
	}

	static SkillGap compare(List<String> profile, List<Requirement> confirmed) {
		var known = new HashSet<String>();
		for (String name : profile) {
			known.add(new SkillName(name).getKey());
		}

		// Confirmation enforces one category per key. Keep the job's spelling in each group.
		var distinct = new TreeMap<String, Requirement>();
		for (Requirement skill : confirmed) {
			distinct.putIfAbsent(new SkillName(skill.name()).getKey(), skill);
		}
		var matched = new ArrayList<String>();
		var missing = new ArrayList<String>();
		var preferred = new ArrayList<String>();
		distinct.forEach((key, skill) -> {
			if (!skill.required()) {
				preferred.add(skill.name());
			} else if (known.contains(key)) {
				matched.add(skill.name());
			} else {
				missing.add(skill.name());
			}
		});

		int required = matched.size() + missing.size();
		Integer coverage = required == 0 ? null : (int) Math.round(100.0 * matched.size() / required);
		return new SkillGap(matched, missing, preferred, matched.size(), required, coverage);
	}
}
