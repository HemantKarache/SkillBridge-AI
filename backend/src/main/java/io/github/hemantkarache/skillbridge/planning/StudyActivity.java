package io.github.hemantkarache.skillbridge.planning;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import io.github.hemantkarache.skillbridge.catalogue.ExerciseReleases;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.Completion;

/** Seven local dates for display, plus streaks across all of this student's approved plans. */
record StudyActivity(List<Day> days, int currentStreak, int longestStreak) {

	record Day(LocalDate date, List<Credit> exercises) {}
	record Credit(String title, int minutes) {}

	static StudyActivity from(Map<String, Completion> history, LocalDate today, ZoneId zone) {
		// Keep older dates for streaks, without returning older exercise details.
		var byDate = new TreeMap<LocalDate, List<String>>();
		history.forEach((key, completion) -> {
			var date = LocalDate.ofInstant(completion.completedAt(), zone);
			if (!date.isAfter(today)) {
				byDate.computeIfAbsent(date, ignored -> new ArrayList<>()).add(key);
			}
		});

		int run = 0;
		int longest = 0;
		LocalDate previous = null;
		for (var date : byDate.keySet()) {
			run = date.minusDays(1).equals(previous) ? run + 1 : 1;
			longest = Math.max(longest, run);
			previous = date;
		}
		// An unfinished day doesn't break yesterday's streak.
		int current = previous != null && !previous.isBefore(today.minusDays(1)) ? run : 0;

		var newestFirst = Comparator.comparing((String key) -> history.get(key).completedAt())
				.reversed().thenComparing(Comparator.naturalOrder());
		var days = today.minusDays(6).datesUntil(today.plusDays(1)).map(date -> {
			var credits = byDate.getOrDefault(date, List.of()).stream().sorted(newestFirst)
					.map(key -> credit(key, history.get(key))).toList();
			return new Day(date, credits);
		}).toList();
		return new StudyActivity(days, current, longest);
	}

	private static Credit credit(String key, Completion completion) {
		try {
			var catalogue = ExerciseReleases.forRevision(completion.catalogueRev());
			return new Credit(catalogue.exercise(key).title(), completion.minutesUsed());
		} catch (IllegalArgumentException unavailable) {
			// A missing historical title must not prevent loading an otherwise valid current plan.
			return new Credit(null, completion.minutesUsed());
		}
	}

	@Override
	public String toString() {
		return "StudyActivity[redacted]";
	}
}
