package io.github.hemantkarache.skillbridge.comparison;

import java.util.List;

/** Coverage is undefined when the student has confirmed no required skills. */
public record SkillGap(List<String> matchedRequired, List<String> missingRequired, List<String> preferred,
		int matchedCount, int requiredCount, Integer coveragePercent) {

	public SkillGap {
		matchedRequired = List.copyOf(matchedRequired);
		missingRequired = List.copyOf(missingRequired);
		preferred = List.copyOf(preferred);
	}

	@Override
	public String toString() {
		return "SkillGap[redacted]";
	}
}
