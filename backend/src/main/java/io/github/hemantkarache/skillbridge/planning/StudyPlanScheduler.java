package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import io.github.hemantkarache.skillbridge.catalogue.Exercise;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseCatalogue;
import io.github.hemantkarache.skillbridge.comparison.SkillGap;
import io.github.hemantkarache.skillbridge.planning.ExerciseSelector.Selection;
import io.github.hemantkarache.skillbridge.planning.ExerciseSelector.Task;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.Day;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.HoldReason;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.Unscheduled;

/** A single student's planning inputs, captured once for a repeatable preview. */
final class StudyPlanScheduler {

	record Completion(Instant completedAt, int minutesUsed, String catalogueRev) {
		// Scheduling alone needs just the time and the original estimate.
		Completion(Instant completedAt, int minutesUsed) {
			this(completedAt, minutesUsed, null);
		}

		Completion {
			Objects.requireNonNull(completedAt);
			if (minutesUsed <= 0) {
				throw new IllegalArgumentException("Completion minutes must be positive");
			}
		}
	}

	private final ExerciseCatalogue catalogue;
	private final StudyWindow window;
	private final Set<String> completedKeys;
	private final long minutesUsedToday;

	// Pass the student's full completion history, keyed by stable exercise ID.
	StudyPlanScheduler(ExerciseCatalogue catalogue, StudyGoalUpdate goal, Map<String, Completion> history, Clock clock) {
		this.catalogue = catalogue;
		window = StudyWindow.resolve(goal.targetRole(), goal.deadline(), goal.dailyMinutes(), goal.timeZone(), clock);
		var completions = Map.copyOf(history);
		completedKeys = completions.keySet();

		minutesUsedToday = minutesUsedOn(window.today(), window.zone(), completions);
	}

	static long minutesUsedOn(LocalDate date, ZoneId zone, Map<String, Completion> history) {
		// Consecutive local midnights can be 23 or 25 hours apart. Use the estimate saved at completion.
		Instant start = date.atStartOfDay(zone).toInstant();
		Instant end = date.plusDays(1).atStartOfDay(zone).toInstant();
		return history.values().stream()
				.filter(item -> !item.completedAt().isBefore(start) && item.completedAt().isBefore(end))
				.mapToLong(Completion::minutesUsed).sum();
	}

	/** Initial plan or a rebuild after profile or confirmed job changes. */
	StudySchedule preview(SkillGap comparison, Set<String> deferred) {
		return schedule(ExerciseSelector.select(catalogue, comparison, completedKeys), deferred);
	}

	/** A missed day, time change or deferral retains the previous plan's tasks, reasons and unsupported gaps. */
	StudySchedule reschedule(StudySchedule previous, Set<String> deferred) {
		return reschedule(previous.catalogueRevision(), previous.selection(), deferred);
	}

	StudySchedule reschedule(String revision, Selection old, Set<String> deferred) {
		if (!revision.equals(catalogue.revision())) {
			throw new IllegalArgumentException("Use the previous plan's catalogue revision");
		}
		var updated = new ArrayList<Task>();
		for (Task task : old.tasks()) {
			boolean done = completedKeys.contains(task.exercise().key());
			if (task.completed() && !done) {
				throw new IllegalArgumentException("Missing previous completion");
			}
			updated.add(new Task(task.exercise(), task.whySelected(), done));
		}
		return schedule(new Selection(old.needsJobReview(), updated, old.gapsWithoutExercises()), deferred);
	}

	static final class InvalidDeferral extends IllegalArgumentException {
		InvalidDeferral() {
			super("Only pending exercises in this plan can be deferred");
		}
	}

	private StudySchedule schedule(Selection selection, Set<String> deferred) {
		var pending = new HashMap<String, Task>();
		for (Task task : selection.tasks()) {
			if (!task.completed()) {
				pending.put(task.exercise().key(), task);
			}
		}
		if (!pending.keySet().containsAll(deferred)) {
			throw new InvalidDeferral();
		}

		var satisfied = new HashSet<>(completedKeys);
		var days = new ArrayList<Day>();
		var date = window.today();
		int available = (int) Math.max(0L, window.dailyMinutes() - minutesUsedToday);
		while (!date.isAfter(window.deadline())) {
			var tasks = new ArrayList<Task>();
			int remaining = available;
			while (remaining > 0) {
				Exercise next = nextExercise(pending, satisfied, deferred, remaining);
				if (next == null) {
					break;
				}
				tasks.add(pending.remove(next.key()));
				satisfied.add(next.key());
				remaining -= next.minutes();
			}
			if (!tasks.isEmpty() || date.equals(window.today())) {
				days.add(new Day(date, available, tasks));
			}

			// After a whole unused day, the next day has the exact same candidates and capacity.
			if (pending.isEmpty() || (tasks.isEmpty() && available == window.dailyMinutes())) {
				break;
			}
			// A zone can skip a civil date when its offset changes across the date line.
			date = date.plusDays(1).atStartOfDay(window.zone()).toLocalDate();
			available = window.dailyMinutes();
		}
		return new StudySchedule(catalogue.revision(), window, minutesUsedToday, selection, days,
				explainHolds(pending, deferred));
	}

	// Recheck priority after every placement. A child just unlocked may outrank an independent task.
	private Exercise nextExercise(Map<String, Task> pending, Set<String> satisfied, Set<String> deferred, int minutes) {
		for (Exercise exercise : catalogue.published()) {
			if (pending.containsKey(exercise.key()) && !deferred.contains(exercise.key())
					&& exercise.minutes() <= minutes && satisfied.containsAll(exercise.prerequisites())) {
				return exercise;
			}
		}
		return null;
	}

	private List<Unscheduled> explainHolds(Map<String, Task> pending, Set<String> deferred) {
		var holds = new ArrayList<Unscheduled>();
		for (Exercise exercise : catalogue.dependencyOrder()) {
			Task task = pending.get(exercise.key());
			if (task == null) {
				continue;
			}
			var blockers = exercise.prerequisites().stream().filter(pending::containsKey).toList();
			if (deferred.contains(exercise.key())) {
				holds.add(new Unscheduled(task, HoldReason.DEFERRED, List.of()));
			} else if (!blockers.isEmpty()) {
				holds.add(new Unscheduled(task, HoldReason.BLOCKED, blockers));
			} else if (exercise.minutes() > window.dailyMinutes()) {
				holds.add(new Unscheduled(task, HoldReason.TOO_LONG, List.of()));
			} else {
				holds.add(new Unscheduled(task, HoldReason.NO_TIME, List.of()));
			}
		}
		return holds;
	}
}
