package io.github.hemantkarache.skillbridge.planning;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.hemantkarache.skillbridge.planning.ExerciseSelector.Selection;
import io.github.hemantkarache.skillbridge.planning.ExerciseSelector.Task;

/** A proposal only. Keep the full membership so a time change cannot discard completed work. */
record StudySchedule(String catalogueRevision, StudyWindow window, long minutesUsedToday,
		Selection selection, List<Day> days, List<Unscheduled> unscheduled) {

	StudySchedule {
		days = List.copyOf(days);
		unscheduled = List.copyOf(unscheduled);
	}

	enum HoldReason {
		DEFERRED, BLOCKED, TOO_LONG, NO_TIME
	}

	record Unscheduled(Task task, HoldReason reason, List<String> blockedBy) {
		Unscheduled {
			blockedBy = List.copyOf(blockedBy);
		}
	}

	// List order defines the positions within this day. Completed tasks never occupy a slot.
	record Day(LocalDate date, int availableMinutes, List<Task> tasks) {
		Day {
			tasks = List.copyOf(tasks);
		}

		int scheduledMinutes() {
			return tasks.stream().mapToInt(task -> task.exercise().minutes()).sum();
		}

		int freeMinutes() {
			return availableMinutes - scheduledMinutes();
		}
	}

	record Move(String exerciseKey, LocalDate from, LocalDate to) {
	}

	List<Task> completed() {
		return selection.tasks().stream().filter(Task::completed).toList();
	}

	// Store today and dates with pending work. A distant deadline must not allocate years of empty days.
	Day dayOn(LocalDate date) {
		if (date.isBefore(window.today()) || date.isAfter(window.deadline())
				|| !date.atStartOfDay(window.zone()).toLocalDate().equals(date)) {
			throw new IllegalArgumentException("Date is outside the study window");
		}
		return days.stream().filter(day -> day.date().equals(date)).findFirst()
				.orElseGet(() -> new Day(date, window.dailyMinutes(), List.of()));
	}

	/** Only compare tasks with slots on both plans. Newly held tasks are listed in unscheduled. */
	List<Move> movesFrom(StudySchedule previous) {
		var original = new HashMap<String, LocalDate>();
		for (Day day : previous.days()) {
			for (Task task : day.tasks()) {
				original.put(task.exercise().key(), day.date());
			}
		}
		return movesFrom(original);
	}

	List<Move> movesFrom(Map<String, LocalDate> original) {
		var moves = new ArrayList<Move>();
		for (Day day : days) {
			for (Task task : day.tasks()) {
				String key = task.exercise().key();
				LocalDate from = original.get(key);
				if (from != null && !from.equals(day.date())) {
					moves.add(new Move(key, from, day.date()));
				}
			}
		}
		return List.copyOf(moves);
	}

	@Override
	public String toString() {
		return "StudySchedule[redacted]";
	}
}
