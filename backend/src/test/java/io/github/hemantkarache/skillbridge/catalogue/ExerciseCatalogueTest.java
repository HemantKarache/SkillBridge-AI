package io.github.hemantkarache.skillbridge.catalogue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExerciseCatalogueTest {

	@Test
	void pinsTheFirstReleaseWithoutFallingBackForUnknownVersions() {
		var catalogue = ExerciseReleases.forRevision("exercises-1");
		assertEquals(catalogue, ExerciseReleases.current());
		assertEquals("exercises-1", catalogue.revision());
		assertEquals("Display skills in React", catalogue.exercise("react-skills").title());
		assertThrows(IllegalArgumentException.class, () -> ExerciseReleases.forRevision("unpublished"));
		assertThrows(IllegalArgumentException.class, () -> catalogue.exercise("missing"));
	}

	@Test
	void coversEveryRecognisedSkillWithConcreteExercises() {
		var exercises = ExerciseReleases.current().published();
		assertEquals(27, exercises.size());
		assertEquals(Set.copyOf(SkillCatalogue.spellings().values()),
				exercises.stream().map(Exercise::skill).collect(Collectors.toSet()));
		for (var exercise : exercises) {
			assertTrue(exercise.minutes() > 0);
			assertFalse(exercise.completionCheck().isBlank());
			assertFalse(exercise.reason().isBlank());
		}
	}

	@Test
	void reproducesTheInternshipDependenciesAndEstimates() {
		var sample = ExerciseReleases.current().dependencyOrder().subList(0, 5);
		assertEquals(List.of("http-rest", "spring-skills", "spring-unknown", "react-skills", "react-retry"),
				sample.stream().map(Exercise::key).toList());
		assertEquals(List.of(List.of(), List.of("http-rest"), List.of("spring-skills"),
				List.of("spring-skills"), List.of("spring-unknown", "react-skills")),
				sample.stream().map(Exercise::prerequisites).toList());
		assertTrue(sample.stream().allMatch(exercise -> exercise.minutes() == 60));
	}

	@Test
	void givesNewlyReadyWorkItsPublishedPriorityEvenWithForwardReferences() {
		var catalogue = catalogue(task("z", "b"), task("b"), task("a"));
		assertEquals(List.of("z", "b", "a"), catalogue.published().stream().map(Exercise::key).toList());
		assertEquals(List.of("b", "z", "a"), catalogue.dependencyOrder().stream().map(Exercise::key).toList());
	}

	@Test
	void rejectsDuplicateExerciseKeys() {
		assertThrows(IllegalArgumentException.class, () -> catalogue(task("a"), task("a")));
	}

	@Test
	void rejectsRepeatedOrMissingPrerequisites() {
		assertThrows(IllegalArgumentException.class, () -> task("a", "b", "b"));
		var error = assertThrows(IllegalArgumentException.class, () -> catalogue(task("end", "start")));
		assertTrue(error.getMessage().contains("start"));
		assertTrue(error.getMessage().contains("end"));
	}

	@Test
	void reportsASelfReferenceAsBlocked() {
		var cycle = assertThrows(ExerciseCatalogue.DependencyCycle.class, () -> catalogue(task("a", "a")));
		assertEquals(List.of("a"), cycle.blockedKeys());
	}

	@Test
	void listsOnlyTheCycleAndItsDependantsInPublishedOrder() {
		var cycle = assertThrows(ExerciseCatalogue.DependencyCycle.class, () -> catalogue(
				task("free"), task("downstream", "a"), task("b", "a"), task("a", "b", "free"), task("ok", "free")));
		assertEquals(List.of("downstream", "b", "a"), cycle.blockedKeys());
		assertThrows(UnsupportedOperationException.class, () -> cycle.blockedKeys().clear());
	}

	@Test
	void respectsRevisionAndExerciseKeyStorageLimits() {
		String revision = "r".repeat(64);
		String key = "a".repeat(96);
		var catalogue = new ExerciseCatalogue(revision, List.of(task(key)));
		assertEquals(key, catalogue.exercise(key).key());
		assertThrows(IllegalArgumentException.class, () -> task(key + "a"));
		assertThrows(IllegalArgumentException.class, () -> task("invalid key"));
		assertThrows(IllegalArgumentException.class, () -> new ExerciseCatalogue(revision + "x", List.of()));
		assertThrows(IllegalArgumentException.class, () -> new ExerciseCatalogue("", List.of()));
	}

	@Test
	void requiresCanonicalSkillNamesInPublishedData() {
		for (String skill : List.of("React.js", "ReactJS", "Unknown")) {
			assertThrows(IllegalArgumentException.class,
					() -> new Exercise("item", skill, "Title", 30, "Reason", "Check", List.of()));
		}
	}

	@Test
	void requiresAnEstimateThatCanFitAWholeDay() {
		for (int minutes : List.of(0, -1, 1441)) {
			assertThrows(IllegalArgumentException.class,
					() -> new Exercise("item", "SQL", "Title", minutes, "Reason", "Check", List.of()));
		}
		for (int minutes : List.of(1, 1440)) {
			assertEquals(minutes, new Exercise("item", "SQL", "Title", minutes, "Reason", "Check", List.of()).minutes());
		}
	}

	@Test
	void requiresATitleReasonAndCompletionCheck() {
		assertThrows(IllegalArgumentException.class,
				() -> new Exercise("item", "SQL", " ", 30, "Reason", "Check", List.of()));
		assertThrows(IllegalArgumentException.class,
				() -> new Exercise("item", "SQL", "Title", 30, null, "Check", List.of()));
		assertThrows(IllegalArgumentException.class,
				() -> new Exercise("item", "SQL", "Title", 30, "Reason", "\u00a0", List.of()));
	}

	@Test
	void limitsDirectAndPrerequisiteExplanationsByCodePoint() {
		String limit = "💡".repeat(500);
		var item = new Exercise("item", "SQL", "Title", 30, limit, "Check", List.of());
		assertEquals(limit, item.reason());
		assertThrows(IllegalArgumentException.class,
				() -> new Exercise("item", "SQL", "Title", 30, limit + "a", "Check", List.of()));
		assertThrows(IllegalArgumentException.class,
				() -> new Exercise("item", "SQL", limit, 30, "Reason", "Check", List.of()));
	}

	@Test
	void takesImmutableCopiesOfBothLists() {
		var parents = new ArrayList<>(List.of("a"));
		var child = new Exercise("b", "SQL", "Title", 30, "Reason", "Check", parents);
		var input = new ArrayList<>(List.of(child, task("a")));
		var catalogue = new ExerciseCatalogue("test", input);
		input.clear();
		parents.clear();
		assertEquals(2, catalogue.published().size());
		assertEquals(List.of("a"), catalogue.exercise("b").prerequisites());
		assertThrows(UnsupportedOperationException.class, () -> child.prerequisites().clear());
		assertThrows(UnsupportedOperationException.class, () -> catalogue.published().clear());
		assertThrows(UnsupportedOperationException.class, () -> catalogue.dependencyOrder().clear());
	}

	@Test
	void ordersOneHundredExercisesPublishedBackwards() {
		var chain = IntStream.range(0, 100).mapToObj(i -> i == 0 ? task("e0") : task("e" + i, "e" + (i - 1))).toList();
		var catalogue = new ExerciseCatalogue("test", chain.reversed());
		assertEquals(chain, catalogue.dependencyOrder());
	}

	@Test
	void aRejectedReleaseNeverReplacesAValidArchiveOrPoisonsLaterReads() {
		var bad = new ExerciseRelease("invalid-2", () -> List.of(task("a", "b"), task("b", "a")));
		assertEquals("invalid-2", bad.revision());
		for (int i = 0; i < 2; i++) {
			var failure = assertThrows(ExerciseRelease.Unavailable.class, bad::catalogue);
			assertTrue(failure.getCause() instanceof ExerciseCatalogue.DependencyCycle);
			assertEquals(List.of("Title", "Title"), failure.blockedExercises());
			assertEquals("exercises-1", ExerciseReleases.forRevision("exercises-1").revision());
		}
	}

	@Test
	void missingPrerequisitesDoNotInventBlockedTitlesOrUseAnotherRelease() {
		var bad = new ExerciseRelease("missing-parent", () -> List.of(task("a", "unknown")));
		var failure = assertThrows(ExerciseRelease.Unavailable.class, bad::catalogue);
		assertTrue(failure.blockedExercises().isEmpty());
		assertThrows(ExerciseRelease.Unavailable.class, () -> ExerciseReleases.forRevision("missing-parent"));
	}

	private static ExerciseCatalogue catalogue(Exercise... tasks) {
		return new ExerciseCatalogue("test", List.of(tasks));
	}

	private static Exercise task(String key, String... parents) {
		return new Exercise(key, "Java", "Title", 30, "Reason", "Check", List.of(parents));
	}
}
