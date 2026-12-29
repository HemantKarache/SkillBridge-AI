package io.github.hemantkarache.skillbridge.planning;

import java.util.List;
import java.util.Set;

import io.github.hemantkarache.skillbridge.catalogue.Exercise;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseCatalogue;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseReleases;
import io.github.hemantkarache.skillbridge.comparison.SkillGap;
import org.junit.jupiter.api.Test;

import static io.github.hemantkarache.skillbridge.planning.ExerciseSelector.select;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExerciseSelectorTest {

	private static final ExerciseCatalogue CATALOGUE = ExerciseReleases.current();
	private static final SkillGap INTERNSHIP = new SkillGap(List.of("Git", "Java", "SQL"),
			List.of("React", "REST APIs", "Spring Boot"), List.of("Docker"), 3, 6, 50);

	@Test
	void selectsTheFiveReferenceTasksWithoutAddingMatchedOrPreferredSkills() {
		var result = select(CATALOGUE, INTERNSHIP, Set.of());
		assertEquals(List.of("http-rest", "spring-skills", "spring-unknown", "react-skills", "react-retry"),
				keys(result));
		assertEquals(300, result.tasks().stream().mapToInt(task -> task.exercise().minutes()).sum());
		assertTrue(result.tasks().stream().noneMatch(ExerciseSelector.Task::completed));
		assertTrue(result.gapsWithoutExercises().isEmpty());
		assertFalse(result.needsJobReview());
	}

	@Test
	void selectsOnlyTheMissingRestExerciseForFourOfFive() {
		var gap = new SkillGap(List.of("Git", "Java", "React", "Spring Boot"),
				List.of("REST API"), List.of("Docker", "GraphQL"), 4, 5, 80);
		var result = select(CATALOGUE, gap, Set.of());
		assertEquals(List.of("http-rest"), keys(result));
		assertTrue(result.gapsWithoutExercises().isEmpty());
	}

	@Test
	void distinguishesFullCoverageFromHavingNoConfirmedRequiredSkills() {
		var covered = new SkillGap(List.of("React"), List.of(), List.of("Docker"), 1, 1, 100);
		var noRequired = new SkillGap(List.of(), List.of(), List.of("Docker"), 0, 0, null);
		assertEquals(new ExerciseSelector.Selection(false, List.of(), List.of()),
				select(CATALOGUE, covered, Set.of("react-skills")));
		assertEquals(new ExerciseSelector.Selection(true, List.of(), List.of()),
				select(CATALOGUE, noRequired, Set.of()));
	}

	@Test
	void selectsSharedAndTransitivePrerequisitesOnceAndExplainsTheirPurpose() {
		var result = select(CATALOGUE, missing("React.js"), Set.of());
		assertEquals(List.of("http-rest", "spring-skills", "spring-unknown", "react-skills", "react-retry"),
				keys(result));
		assertTrue(result.tasks().getFirst().whySelected().contains("Build a Spring Boot endpoint"));
		assertTrue(result.tasks().get(2).whySelected().contains("Handle an error in React"));
		assertEquals(CATALOGUE.exercise("react-skills").reason(), result.tasks().get(3).whySelected());
	}

	@Test
	void preservesTheDirectReasonWhenAGapAlsoServesAsAPrerequisite() {
		var result = select(CATALOGUE, missing("REST APIs", "SpringBoot"), Set.of());
		assertEquals(List.of("http-rest", "spring-skills", "spring-unknown"), keys(result));
		assertEquals(CATALOGUE.exercise("http-rest").reason(), result.tasks().getFirst().whySelected());
	}

	@Test
	void creditsCompletedMembersAndIgnoresUnrelatedHistory() {
		var done = Set.of("http-rest", "spring-skills", "git-review", "old-release-task");
		var result = select(CATALOGUE, INTERNSHIP, done);
		assertEquals(List.of(true, true, false, false, false),
				result.tasks().stream().map(ExerciseSelector.Task::completed).toList());
		assertEquals(180, result.tasks().stream().filter(task -> !task.completed())
				.mapToInt(task -> task.exercise().minutes()).sum());
		assertEquals(50, INTERNSHIP.coveragePercent().intValue());
	}

	@Test
	void completedPrerequisitesDoNotReopenEarlierWork() {
		var result = select(CATALOGUE, missing("React"), Set.of("spring-skills"));
		assertEquals(List.of("spring-skills", "spring-unknown", "react-skills", "react-retry"), keys(result));
		assertTrue(result.tasks().getFirst().completed());
	}

	@Test
	void retainsUnknownNamesOnceInKeyOrderAndKeepsTheConfirmedSpelling() {
		var result = select(CATALOGUE, missing("GraphQL", "C++", "GRAPHQL", "Git"), Set.of());
		assertEquals(List.of("git-review"), keys(result));
		assertEquals(List.of("C++", "GraphQL"), result.gapsWithoutExercises());
		assertFalse(result.toString().contains("GraphQL"));
	}

	@Test
	void keepsAnUnsupportedGapEvenWhenNoExerciseCanBeSelected() {
		var result = select(CATALOGUE, missing("React Native"), Set.of());
		assertEquals(new ExerciseSelector.Selection(false, List.of(), List.of("React Native")), result);
	}

	@Test
	void aliasesAndInputOrderDoNotChangeTaskOrderOrReasons() {
		var result = select(CATALOGUE, missing("React", "Spring Boot", "REST APIs"), Set.of());
		assertEquals(result, select(CATALOGUE, missing("REST", "springboot", "ReactJS", "React.js"), Set.of()));
		assertEquals(List.of("js-filter"), keys(select(CATALOGUE, missing("JS"), Set.of())));
	}

	@Test
	void leavesLongWorkIntactForTheSchedulerAndKeepsUnsupportedSkillsSeparate() {
		var result = select(CATALOGUE, missing("GraphQL", "Hibernate"), Set.of());
		assertEquals(90, result.tasks().getFirst().exercise().minutes());
		assertEquals(List.of("GraphQL"), result.gapsWithoutExercises());
	}

	@Test
	void handlesDependenciesThatAppearLaterInThePublishedList() {
		var child = new Exercise("child", "React", "Child", 30, "Reason", "Check", List.of("parent"));
		var parent = new Exercise("parent", "Java", "Parent", 30, "Reason", "Check", List.of());
		var catalogue = new ExerciseCatalogue("test", List.of(child, parent));
		assertEquals(List.of("parent", "child"), keys(select(catalogue, missing("React"), Set.of())));
	}

	@Test
	void exposesImmutableResults() {
		var result = select(CATALOGUE, missing("Git", "GraphQL"), Set.of());
		assertThrows(UnsupportedOperationException.class, () -> result.tasks().clear());
		assertThrows(UnsupportedOperationException.class, () -> result.gapsWithoutExercises().clear());
	}

	private static SkillGap missing(String... skills) {
		return new SkillGap(List.of(), List.of(skills), List.of(), 0, skills.length, 0);
	}

	private static List<String> keys(ExerciseSelector.Selection result) {
		return result.tasks().stream().map(task -> task.exercise().key()).toList();
	}
}
