package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import io.github.hemantkarache.skillbridge.catalogue.Exercise;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseCatalogue;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseReleases;
import io.github.hemantkarache.skillbridge.comparison.SkillGap;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.Completion;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.HoldReason;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.Move;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudyPlanSchedulerTest {

	private static final LocalDate FIRST = LocalDate.of(2026, 12, 23);
	private static final LocalDate SECOND = FIRST.plusDays(1);
	private static final LocalDate LAST = FIRST.plusDays(2);
	private static final ExerciseCatalogue RELEASE = ExerciseReleases.current();
	private static final SkillGap INTERNSHIP = new SkillGap(List.of("Java", "SQL", "Git"),
			List.of("REST APIs", "Spring Boot", "React"), List.of("Docker"), 3, 6, 50);
	private static final Map<String, Completion> DAY_ONE = Map.of(
			"http-rest", new Completion(Instant.parse("2026-12-23T03:00:00Z"), 60),
			"spring-skills", new Completion(Instant.parse("2026-12-23T04:00:00Z"), 60));

	@Test
	void fitsTheReferenceInternshipAcrossThreeInclusiveDays() {
		var plan = reference();
		assertEquals("exercises-1", plan.catalogueRevision());
		assertEquals(List.of("http-rest", "spring-skills"), keys(plan, FIRST));
		assertEquals(List.of("spring-unknown", "react-skills"), keys(plan, SECOND));
		assertEquals(List.of("react-retry"), keys(plan, LAST));
		assertEquals(List.of(120, 120, 60), plan.days().stream().map(StudySchedule.Day::scheduledMinutes).toList());
		assertEquals(60, plan.dayOn(LAST).freeMinutes());
		assertTrue(plan.unscheduled().isEmpty());
		assertTrue(plan.completed().isEmpty());
	}

	@Test
	void missingDayTwoKeepsCreditAndFlagsOnlyTheLastHour() {
		var original = reference();
		var plan = scheduler(RELEASE, LAST, LAST, 120, DAY_ONE).reschedule(original, Set.of());
		assertEquals(2, plan.completed().size());
		assertEquals(5, plan.selection().tasks().size());
		assertEquals(List.of("spring-unknown", "react-skills"), keys(plan, LAST));
		assertEquals(List.of(new Move("spring-unknown", SECOND, LAST), new Move("react-skills", SECOND, LAST)),
				plan.movesFrom(original));
		assertEquals(List.of(HoldReason.NO_TIME), reasons(plan));
		assertEquals("react-retry", plan.unscheduled().getFirst().task().exercise().key());
		assertEquals(60, plan.unscheduled().getFirst().task().exercise().minutes());
		assertEquals(reference(), original);
	}

	@Test
	void raisingTheBudgetFitsTheRemainingThreeWithoutChangingTheOldProposal() {
		var shortfall = scheduler(RELEASE, LAST, LAST, 120, DAY_ONE).reschedule(reference(), Set.of());
		var revised = scheduler(RELEASE, LAST, LAST, 180, DAY_ONE).reschedule(shortfall, Set.of());
		assertEquals(List.of("spring-unknown", "react-skills", "react-retry"), keys(revised, LAST));
		assertEquals(180, revised.dayOn(LAST).scheduledMinutes());
		assertTrue(revised.unscheduled().isEmpty());
		assertEquals(shortfall.completed(), revised.completed());
		assertEquals(120, shortfall.window().dailyMinutes());
		assertEquals(1, shortfall.unscheduled().size());
	}

	@Test
	void extendingTheDeadlineMovesOnlyTheRemainingExerciseToTheExtraDay() {
		var revised = scheduler(RELEASE, LAST, LAST.plusDays(1), 120, DAY_ONE).reschedule(reference(), Set.of());
		assertEquals(List.of("spring-unknown", "react-skills"), keys(revised, LAST));
		assertEquals(List.of("react-retry"), keys(revised, LAST.plusDays(1)));
		assertTrue(revised.unscheduled().isEmpty());
	}

	@Test
	void aTimeOnlyRevisionRetainsEarlierPrerequisitesEvenWhenTheirChildIsComplete() {
		var original = scheduler(RELEASE, FIRST, LAST, 120, Map.of()).preview(missing("React"), Set.of());
		var revised = scheduler(RELEASE, SECOND, LAST, 120, DAY_ONE).reschedule(original, Set.of());
		assertEquals(5, revised.selection().tasks().size());
		assertEquals(2, revised.completed().size());
		assertEquals("http-rest", revised.completed().getFirst().exercise().key());
		assertEquals(original.selection().tasks().getFirst().whySelected(), revised.completed().getFirst().whySelected());
	}

	@Test
	void changingSkillsRebuildsMembershipAndCreditsOnlyExercisesStillInThePlan() {
		var plan = scheduler(RELEASE, SECOND, LAST, 120, DAY_ONE).preview(missing("REST API"), Set.of());
		assertEquals(1, plan.selection().tasks().size());
		assertEquals("http-rest", plan.completed().getFirst().exercise().key());
		assertEquals(0, plan.dayOn(SECOND).scheduledMinutes());
		assertTrue(plan.unscheduled().isEmpty());
	}

	@Test
	void handlesFullyMatchedAndPreferredOnlyJobsSeparately() {
		var engine = scheduler(RELEASE, FIRST, LAST, 60, Map.of());
		var covered = engine.preview(new SkillGap(List.of("Java"), List.of(), List.of("Docker"), 1, 1, 100), Set.of());
		var review = engine.preview(new SkillGap(List.of(), List.of(), List.of("Docker"), 0, 0, null), Set.of());
		assertFalse(covered.selection().needsJobReview());
		assertTrue(review.selection().needsJobReview());
		assertTrue(covered.selection().tasks().isEmpty());
		assertTrue(review.selection().tasks().isEmpty());
	}

	@Test
	void separatesMissingExercisesFromExercisesThatExceedTheDailyLimit() {
		var plan = scheduler(RELEASE, FIRST, LAST, 60, Map.of()).preview(missing("GraphQL", "Hibernate"), Set.of());
		assertEquals(List.of("GraphQL"), plan.selection().gapsWithoutExercises());
		assertEquals(1, plan.selection().tasks().size());
		assertEquals(List.of(HoldReason.TOO_LONG), reasons(plan));
		assertEquals(90, plan.unscheduled().getFirst().task().exercise().minutes());
		assertEquals(0, plan.dayOn(FIRST).scheduledMinutes());
	}

	@Test
	void fitsAShorterIndependentExerciseInTodaysLeftoverTime() {
		var catalogue = catalogue(task("a", 45), task("b", 30), task("c", 15));
		var plan = custom(catalogue, 60, Set.of());
		assertEquals(List.of("a", "c"), keys(plan, FIRST));
		assertEquals(List.of("b"), keys(plan, SECOND));
		assertEquals(0, plan.dayOn(FIRST).freeMinutes());
	}

	@Test
	void doesNotPullAChildAheadOfAParentThatMustWaitForTomorrow() {
		var catalogue = catalogue(task("a", 45), task("b", 30), task("child", 15, "b"));
		var plan = custom(catalogue, 60, Set.of());
		assertEquals(List.of("a"), keys(plan, FIRST));
		assertEquals(15, plan.dayOn(FIRST).freeMinutes());
		assertEquals(List.of("b", "child"), keys(plan, SECOND));
	}

	@Test
	void usesPublishedPriorityAgainAfterUnlockingAChild() {
		var catalogue = catalogue(task("child", 30, "parent"), task("parent", 30), task("other", 30));
		var plan = custom(catalogue, 60, Set.of());
		assertEquals(List.of("parent", "child"), keys(plan, FIRST));
		assertEquals(List.of("other"), keys(plan, SECOND));
	}

	@Test
	void anAlreadyCompletedParentMakesItsChildReadyAtTheStart() {
		var catalogue = catalogue(task("child", 60, "parent"), task("other", 60), task("parent", 60));
		var history = Map.of("parent", new Completion(Instant.parse("2026-12-22T10:00:00Z"), 60));
		var plan = scheduler(catalogue, FIRST, LAST, 60, history).preview(missing("Java"), Set.of());
		assertEquals(List.of("child"), keys(plan, FIRST));
		assertEquals(List.of("other"), keys(plan, SECOND));
	}

	@Test
	void deferredPrerequisitesBlockTheirDescendantsButLeaveOtherWorkAvailable() {
		var catalogue = catalogue(task("a", 30), task("b", 30, "a"), task("c", 30, "b"), task("d", 30));
		var plan = custom(catalogue, 60, Set.of("a"));
		assertEquals(List.of("d"), keys(plan, FIRST));
		assertEquals(List.of(HoldReason.DEFERRED, HoldReason.BLOCKED, HoldReason.BLOCKED), reasons(plan));
		assertEquals(List.of("a"), plan.unscheduled().get(1).blockedBy());
		assertEquals(List.of("b"), plan.unscheduled().getLast().blockedBy());
		assertEquals(4, plan.selection().tasks().size());
		assertTrue(plan.completed().isEmpty());
	}

	@Test
	void reportsBothDirectBlockersInDeclaredOrder() {
		var catalogue = catalogue(task("a", 90), task("b", 20), task("c", 10, "b", "a"));
		var plan = custom(catalogue, 60, Set.of("b"));
		assertEquals(List.of(HoldReason.TOO_LONG, HoldReason.DEFERRED, HoldReason.BLOCKED), reasons(plan));
		assertEquals(List.of("b", "a"), plan.unscheduled().getLast().blockedBy());
	}

	@Test
	void aParentWithoutTimeBlocksItsChildAtTheDeadline() {
		var plan = scheduler(RELEASE, FIRST, FIRST, 60, Map.of()).preview(INTERNSHIP, Set.of());
		assertEquals(List.of("http-rest"), keys(plan, FIRST));
		assertEquals(List.of(HoldReason.NO_TIME, HoldReason.BLOCKED, HoldReason.BLOCKED, HoldReason.BLOCKED),
				reasons(plan));
		assertEquals(List.of("spring-unknown", "react-skills"), plan.unscheduled().getLast().blockedBy());
	}

	@Test
	void removingADeferralRestoresTheTasksWithoutChangingAnEarlierPreview() {
		var engine = scheduler(RELEASE, FIRST, LAST, 120, Map.of());
		var held = engine.preview(INTERNSHIP, Set.of("spring-unknown"));
		assertEquals(List.of(HoldReason.DEFERRED, HoldReason.BLOCKED), reasons(held));
		assertEquals(List.of("react-skills"), keys(held, SECOND));
		assertEquals(reference(), engine.reschedule(held, Set.of()));
		assertEquals(2, held.unscheduled().size());
	}

	@Test
	void rejectsDeferralsOutsideThePendingSelection() {
		var engine = scheduler(RELEASE, SECOND, LAST, 120, DAY_ONE);
		for (String key : List.of("http-rest", "docker-site", "unknown")) {
			assertThrows(IllegalArgumentException.class, () -> engine.preview(INTERNSHIP, Set.of(key)));
		}
	}

	@Test
	void willNotRescheduleWithAnotherReleaseOrMissingCompletionHistory() {
		var other = scheduler(new ExerciseCatalogue("other", RELEASE.published()), FIRST, LAST, 120, Map.of());
		var plan = scheduler(RELEASE, SECOND, LAST, 120, DAY_ONE).preview(INTERNSHIP, Set.of());
		assertThrows(IllegalArgumentException.class, () -> other.reschedule(plan, Set.of()));
		var incomplete = scheduler(RELEASE, SECOND, LAST, 120, Map.of());
		assertThrows(IllegalArgumentException.class, () -> incomplete.reschedule(plan, Set.of()));
	}

	@Test
	void supportsLongDeadlinesWithoutCreatingEmptyDaysForEveryDate() {
		var deadline = LocalDate.of(9999, 12, 31);
		var plan = scheduler(RELEASE, FIRST, deadline, 30, Map.of()).preview(INTERNSHIP, Set.of());
		assertEquals(1, plan.days().size());
		assertEquals(30, plan.dayOn(deadline).freeMinutes());
		assertEquals(5, plan.unscheduled().size());
		assertThrows(IllegalArgumentException.class, () -> plan.dayOn(FIRST.minusDays(1)));
		assertThrows(IllegalArgumentException.class, () -> plan.dayOn(deadline.plusDays(1)));
	}

	@Test
	void retainsImmutableSnapshotsAcrossRepeatedCalls() {
		var history = new HashMap<>(DAY_ONE);
		var engine = scheduler(RELEASE, SECOND, LAST, 120, history);
		var deferred = new HashSet<>(Set.of("spring-unknown"));
		var plan = engine.preview(INTERNSHIP, deferred);
		history.clear();
		deferred.clear();
		assertEquals(plan, engine.preview(INTERNSHIP, Set.of("spring-unknown")));
		assertThrows(UnsupportedOperationException.class, () -> plan.days().clear());
		assertThrows(UnsupportedOperationException.class, () -> plan.days().getFirst().tasks().clear());
		assertThrows(UnsupportedOperationException.class, () -> plan.unscheduled().clear());
		assertThrows(UnsupportedOperationException.class, () -> plan.unscheduled().getLast().blockedBy().clear());
		assertFalse(plan.toString().contains("Internship"));
	}

	@Test
	void schedulesOneHundredExercisesOnceEachInTheSameOrderEveryTime() {
		var exercises = IntStream.range(0, 100).mapToObj(i -> task("e" + i, 15)).toList();
		var engine = scheduler(new ExerciseCatalogue("test", exercises), FIRST, FIRST.plusDays(24), 60, Map.of());
		var plan = engine.preview(missing("Java"), Set.of());
		assertEquals(25, plan.days().size());
		var actual = new ArrayList<String>();
		for (var day : plan.days()) {
			assertEquals(60, day.scheduledMinutes());
			actual.addAll(keys(plan, day.date()));
		}
		assertEquals(exercises.stream().map(Exercise::key).toList(), actual);
		assertEquals(plan, engine.preview(missing("Java"), Set.of()));
	}

	private static List<String> keys(StudySchedule plan, LocalDate date) {
		return plan.dayOn(date).tasks().stream().map(task -> task.exercise().key()).toList();
	}

	private static List<HoldReason> reasons(StudySchedule plan) {
		return plan.unscheduled().stream().map(StudySchedule.Unscheduled::reason).toList();
	}

	private static StudySchedule reference() {
		return scheduler(RELEASE, FIRST, LAST, 120, Map.of()).preview(INTERNSHIP, Set.of());
	}

	private static StudySchedule custom(ExerciseCatalogue catalogue, int minutes, Set<String> deferred) {
		return scheduler(catalogue, FIRST, LAST, minutes, Map.of()).preview(missing("Java"), deferred);
	}

	private static StudyPlanScheduler scheduler(ExerciseCatalogue catalogue, LocalDate today,
			LocalDate deadline, int minutes, Map<String, Completion> history) {
		var goal = new StudyGoalUpdate("Internship", deadline, minutes, "Asia/Kolkata", 1);
		var clock = Clock.fixed(today.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
		return new StudyPlanScheduler(catalogue, goal, history, clock);
	}

	private static SkillGap missing(String... names) {
		return new SkillGap(List.of(), List.of(names), List.of(), 0, names.length, 0);
	}

	private static ExerciseCatalogue catalogue(Exercise... exercises) {
		return new ExerciseCatalogue("test", List.of(exercises));
	}

	private static Exercise task(String key, int minutes, String... parents) {
		return new Exercise(key, "Java", key, minutes, "Reason", "Check", List.of(parents));
	}
}
