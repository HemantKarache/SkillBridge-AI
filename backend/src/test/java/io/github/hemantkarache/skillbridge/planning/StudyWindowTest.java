package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.hemantkarache.skillbridge.catalogue.ExerciseReleases;
import io.github.hemantkarache.skillbridge.comparison.SkillGap;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.Completion;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.HoldReason;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudyWindowTest {

	private static final String INDIA = "Asia/Kolkata";
	private static final LocalDate TODAY = LocalDate.of(2027, 1, 1);
	private static final Instant MIDNIGHT = Instant.parse("2026-12-31T18:30:00Z");
	private static final SkillGap REST = new SkillGap(List.of(), List.of("REST APIs"), List.of(), 0, 1, 0);

	@Test
	void usesTheProposedTimeZoneAtTheYearBoundary() {
		var india = plan(INDIA, MIDNIGHT, TODAY, 60, Map.of());
		var utc = plan("UTC", MIDNIGHT, TODAY, 60, Map.of());
		assertEquals(TODAY, india.window().today());
		assertEquals(TODAY.minusDays(1), utc.window().today());
		assertEquals(60, india.dayOn(TODAY).scheduledMinutes());
		assertEquals(0, utc.dayOn(TODAY).scheduledMinutes());
	}

	@Test
	void rejectsAnExpiredDeadlineWithoutLosingCompletedWork() {
		var previous = plan("UTC", MIDNIGHT.minusSeconds(1), TODAY.minusDays(1), 60,
				Map.of("http-rest", new Completion(MIDNIGHT.minusSeconds(100), 60)));
		var failure = assertThrows(InvalidStudyGoal.class, () -> plan(INDIA, MIDNIGHT, TODAY.minusDays(1), 60, Map.of()));
		assertEquals(List.of("deadline"), failure.fields());
		assertEquals(1, previous.completed().size());
	}

	@Test
	void keepsCalendarMidnightsHalfOpenForAllHistoricalCompletions() {
		var history = Map.of(
				"prior", new Completion(MIDNIGHT.minusNanos(1), 40),
				"at-start", new Completion(MIDNIGHT, 15),
				"last", new Completion(MIDNIGHT.plusSeconds(86400).minusNanos(1), 25),
				"next", new Completion(MIDNIGHT.plusSeconds(86400), 50));
		var plan = plan(INDIA, MIDNIGHT.plusSeconds(86399), TODAY, 100, history);
		assertEquals(40L, plan.minutesUsedToday());
		assertEquals(60, plan.dayOn(TODAY).availableMinutes());
		assertEquals(0, plan.dayOn(TODAY).freeMinutes());
		assertTrue(plan.completed().isEmpty());
	}

	@Test
	void chargesTheOriginalRecordedMinutesOnlyOnce() {
		var plan = plan(INDIA, MIDNIGHT, TODAY, 100, Map.of("http-rest", new Completion(MIDNIGHT, 25)));
		assertEquals(25L, plan.minutesUsedToday());
		assertEquals(1, plan.completed().size());
		assertEquals(75, plan.dayOn(TODAY).freeMinutes());
		assertTrue(plan.unscheduled().isEmpty());
		assertTrue(plan.dayOn(TODAY).tasks().isEmpty());
	}

	@Test
	void startsTomorrowWithTheFullBudgetAfterAnOverrun() {
		var plan = plan(INDIA, MIDNIGHT, TODAY.plusDays(1), 60, Map.of("retired", new Completion(MIDNIGHT, 95)));
		assertEquals(0, plan.dayOn(TODAY).availableMinutes());
		assertEquals(0, plan.dayOn(TODAY).scheduledMinutes());
		assertEquals(60, plan.dayOn(TODAY.plusDays(1)).scheduledMinutes());
		assertTrue(plan.unscheduled().isEmpty());
	}

	@Test
	void aPartialDayDoesNotTurnAFittingExerciseIntoAnOversizedOne() {
		var plan = plan(INDIA, MIDNIGHT, TODAY, 60, Map.of("other", new Completion(MIDNIGHT, 1)));
		assertEquals(59, plan.dayOn(TODAY).freeMinutes());
		assertEquals(HoldReason.NO_TIME, plan.unscheduled().getFirst().reason());
	}

	@Test
	void springClockChangeEndsTheDayAfterTwentyThreeHours() {
		var start = Instant.parse("2027-03-14T05:00:00Z");
		var next = Instant.parse("2027-03-15T04:00:00Z");
		var plan = plan("America/New_York", next.minusSeconds(1), LocalDate.of(2027, 3, 14), 100,
				Map.of("at-start", new Completion(start, 20), "next-day", new Completion(next, 25)));
		assertEquals(20L, plan.minutesUsedToday());
		assertEquals(80, plan.days().getFirst().availableMinutes());
	}

	@Test
	void autumnClockChangeIncludesTheTwentyFifthHour() {
		var end = Instant.parse("2027-11-08T05:00:00Z");
		var plan = plan("America/New_York", end.minusSeconds(10), LocalDate.of(2027, 11, 7), 100,
				Map.of("last-hour", new Completion(end.minusSeconds(300), 30), "next-day", new Completion(end, 20)));
		assertEquals(30L, plan.minutesUsedToday());
		assertEquals(70, plan.days().getFirst().availableMinutes());
	}

	@Test
	void skipsALocalDateThatNeverOccurred() {
		var start = Instant.parse("2011-12-29T10:00:00Z");
		var deadline = LocalDate.of(2011, 12, 31);
		var plan = plan("Pacific/Apia", start, deadline, 60, Map.of("other", new Completion(start, 60)));
		assertEquals(60, plan.dayOn(deadline).scheduledMinutes());
		assertThrows(IllegalArgumentException.class, () -> plan.dayOn(deadline.minusDays(1)));
	}

	@Test
	void reportsAllInvalidGoalFieldsAndDoesNotGuessTheTimeZone() {
		var proposal = new StudyGoalUpdate(" \u00a0 ", null, 0, "Not/AZone", 2);
		var failure = assertThrows(InvalidStudyGoal.class, () -> new StudyPlanScheduler(
				ExerciseReleases.current(), proposal, Map.of(), Clock.fixed(MIDNIGHT, ZoneOffset.UTC)));
		assertEquals(List.of("targetRole", "timeZone", "deadline", "dailyMinutes"), failure.fields());
	}

	@Test
	void validatesBothBudgetBoundariesBeforeScheduling() {
		assertEquals(1, plan(INDIA, MIDNIGHT, TODAY, 1, Map.of()).window().dailyMinutes());
		assertEquals(1440, plan(INDIA, MIDNIGHT, TODAY, 1440, Map.of()).window().dailyMinutes());
		for (int minutes : List.of(-1, 0, 1441, 65537)) {
			assertThrows(InvalidStudyGoal.class, () -> plan(INDIA, MIDNIGHT, TODAY, minutes, Map.of()));
		}
	}

	@Test
	void rejectsNonPositiveCompletionEstimates() {
		assertThrows(IllegalArgumentException.class, () -> new Completion(MIDNIGHT, 0));
		assertThrows(IllegalArgumentException.class, () -> new Completion(MIDNIGHT, -10));
	}

	@Test
	void normalisesTheRoleWithoutExposingItInLogOutput() {
		var window = plan(INDIA, MIDNIGHT, TODAY, 30, Map.of()).window();
		assertEquals("Developer", window.targetRole());
		assertFalse(window.toString().contains("Developer"));
	}

	private static StudySchedule plan(String zone, Instant now, LocalDate deadline, int minutes,
			Map<String, Completion> history) {
		var proposal = new StudyGoalUpdate(" Developer ", deadline, minutes, zone, 1);
		var scheduler = new StudyPlanScheduler(ExerciseReleases.current(), proposal, history,
				Clock.fixed(now, ZoneOffset.UTC));
		return scheduler.preview(REST, Set.of());
	}
}
