package io.github.hemantkarache.skillbridge.planning;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.hemantkarache.skillbridge.planning.StudyActivity.Credit;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.Completion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudyActivityTest {

	private static final LocalDate TODAY = LocalDate.of(2027, 1, 1);
	private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
	private static final Instant MIDNIGHT = Instant.parse("2026-12-31T18:30:00Z");

	@Test
	void firstPlanHasSevenEmptyDaysIncludingToday() {
		var week = StudyActivity.from(Map.of(), TODAY, INDIA);
		assertEquals(TODAY.minusDays(6).datesUntil(TODAY.plusDays(1)).toList(),
				week.days().stream().map(StudyActivity.Day::date).toList());
		assertTrue(week.days().stream().allMatch(day -> day.exercises().isEmpty()));
		assertEquals(0, week.currentStreak());
		assertEquals(0, week.longestStreak());
	}

	@Test
	void midnightAndOriginalCreditsFollowTheSavedZoneAcrossNewYear() {
		var history = Map.of("http-rest", new Completion(MIDNIGHT.minusNanos(1), 25, "exercises-1"),
				"spring-skills", new Completion(MIDNIGHT, 35, "exercises-1"));
		var week = StudyActivity.from(history, TODAY, INDIA);
		assertEquals(List.of(new Credit("Review HTTP and REST", 25)), week.days().get(5).exercises());
		assertEquals(List.of(new Credit("Build a Spring Boot endpoint", 35)), week.days().get(6).exercises());
		assertEquals(2, week.currentStreak());
		var utc = StudyActivity.from(history, TODAY, ZoneOffset.UTC);
		assertEquals(2, utc.days().get(5).exercises().size());
		assertTrue(utc.days().get(6).exercises().isEmpty());
		assertEquals(1, utc.currentStreak());
	}

	@Test
	void repeatedHourCountsAsOneStudyDayWithTheNewestCompletionFirst() {
		var history = Map.of(
				"http-rest", new Completion(Instant.parse("2026-11-01T05:30:00Z"), 60, "exercises-1"),
				"git-review", new Completion(Instant.parse("2026-11-01T06:30:00Z"), 30, "exercises-1"));
		var week = StudyActivity.from(history, LocalDate.of(2026, 11, 1), ZoneId.of("America/New_York"));
		assertEquals(List.of(new Credit("Prepare a change for review", 30), new Credit("Review HTTP and REST", 60)),
				week.days().get(6).exercises());
		assertEquals(1, week.longestStreak());
	}

	@Test
	void streaksCanSpanMoreThanAWeekAndExpireAfterAMissedDay() {
		var history = new HashMap<String, Completion>();
		for (int i = 1; i <= 9; i++) {
			var start = TODAY.minusDays(i).atStartOfDay(INDIA).toInstant();
			history.put("prior-" + i, new Completion(start, 30, "retired"));
		}
		var week = StudyActivity.from(history, TODAY, INDIA);
		assertEquals(9, week.currentStreak());
		assertEquals(6L, week.days().stream().filter(day -> !day.exercises().isEmpty()).count());
		var missed = StudyActivity.from(history, TODAY.plusDays(1), INDIA);
		assertEquals(0, missed.currentStreak());
		assertEquals(9, missed.longestStreak());
		history.put("git-review", new Completion(MIDNIGHT.plusSeconds(86400), 30, "exercises-1"));
		var restarted = StudyActivity.from(history, TODAY.plusDays(1), INDIA);
		assertEquals(1, restarted.currentStreak());
		assertEquals(9, restarted.longestStreak());
	}

	@Test
	void unavailableArchivesKeepCreditedMinutesWithoutGuessingTitlesOrCountingFutureDates() {
		var history = Map.of("http-rest", new Completion(MIDNIGHT, 20, "retired"),
				"removed", new Completion(MIDNIGHT, 40, "exercises-1"),
				"git-review", new Completion(MIDNIGHT.plusSeconds(86400), 30, "exercises-1"));
		var week = StudyActivity.from(history, TODAY, INDIA);
		assertEquals(List.of(new Credit(null, 20), new Credit(null, 40)), week.days().get(6).exercises());
		assertEquals(1, week.longestStreak());
	}
}
