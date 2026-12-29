package io.github.hemantkarache.skillbridge.comparison;

import java.util.List;
import java.util.stream.IntStream;

import io.github.hemantkarache.skillbridge.jobs.JobService.Requirement;
import org.junit.jupiter.api.Test;

import static io.github.hemantkarache.skillbridge.comparison.SkillMatcher.compare;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SkillMatcherTest {

	@Test
	void noConfirmedJobHasNoScore() {
		assertEquals(new SkillGap(List.of(), List.of(), List.of(), 0, 0, null),
				compare(List.of("Git"), List.of()));
	}

	@Test
	void allPreferredAsksForReviewEvenWhenKnown() {
		var result = compare(List.of("Docker"), List.of(preferred("Docker"), preferred("Git")));
		assertEquals(List.of("Docker", "Git"), result.preferred());
		assertEquals(0, result.requiredCount());
		assertNull(result.coveragePercent());
	}

	@Test
	void emptyProfileHasZeroCoverageForRequiredSkills() {
		assertEquals(new SkillGap(List.of(), List.of("Java"), List.of(), 0, 1, 0),
				compare(List.of(), List.of(required("Java"))));
	}

	@Test
	void matchesAliasesWithoutMatchingJavaScriptToJava() {
		var result = compare(List.of("JavaScript", "React.js"),
				List.of(required("Java"), required("React"), preferred("Git")));
		assertEquals(new SkillGap(List.of("React"), List.of("Java"), List.of("Git"), 1, 2, 50), result);
	}

	@Test
	void keepsTheFirstConfirmedSpellingAndCountsEachKeyOnce() {
		var result = compare(List.of("ReactJS", "react", "Extra"),
				List.of(required("React.js"), required("React"), required("SQL"), required("sql")));
		assertEquals(new SkillGap(List.of("React.js"), List.of("SQL"), List.of(), 1, 2, 50), result);
	}

	@Test
	void keepsManualSkillsAndMatchesThemByExactKey() {
		var result = compare(List.of("  gRapHql ", "C++", "MySQL"),
				List.of(required("GraphQL"), required("C"), required("SQL"), required("C++")));
		assertEquals(List.of("C++", "GraphQL"), result.matchedRequired());
		assertEquals(List.of("C", "SQL"), result.missingRequired());
	}

	@Test
	void excludesKnownPreferredSkillsAndDoesNotInventWorkAtFullCoverage() {
		var result = compare(List.of("REST", "Docker", "SpringBoot", "JS"),
				List.of(required("Spring Boot"), preferred("Docker"), required("REST APIs")));
		assertEquals(new SkillGap(List.of("REST APIs", "Spring Boot"), List.of(), List.of("Docker"), 2, 2, 100), result);
	}

	@Test
	void roundsFourOfSixAndOrdersEachGroupByKey() {
		var result = compare(List.of("Git", "Java", "MySQL", "React.js", "Spring Boot"),
				List.of(required("Java"), required("REST APIs"), required("Spring Boot"), required("React"),
						required("Git"), preferred("Docker"), required("GraphQL")));
		assertEquals(new SkillGap(List.of("Git", "Java", "React", "Spring Boot"),
				List.of("GraphQL", "REST APIs"), List.of("Docker"), 4, 6, 67), result);
	}

	@Test
	void roundsAnExactHalfUp() {
		var job = IntStream.range(0, 8).mapToObj(i -> required("Skill " + i)).toList();
		assertEquals(13, compare(List.of("Skill 0"), job).coveragePercent().intValue());
	}

	@Test
	void roundsDownBelowHalfAndIsIndependentOfInputOrder() {
		var job = List.of(required("SQL"), required("Java"), required("Git"));
		var result = compare(List.of("Java"), job);
		assertEquals(33, result.coveragePercent().intValue());
		assertEquals(result, compare(List.of("Java"), job.reversed()));
	}

	@Test
	void comparesTheFullListWithoutDroppingUnrecognisedSkills() {
		var job = IntStream.range(0, 100).mapToObj(i -> required("Skill " + i)).toList();
		var result = compare(List.of("skill 99"), job);
		assertEquals(100, result.requiredCount());
		assertEquals(99, result.missingRequired().size());
		assertEquals(1, result.coveragePercent().intValue());
	}

	private static Requirement required(String name) {
		return new Requirement(name, true);
	}

	private static Requirement preferred(String name) {
		return new Requirement(name, false);
	}
}
