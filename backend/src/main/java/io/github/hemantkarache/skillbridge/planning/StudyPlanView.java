package io.github.hemantkarache.skillbridge.planning;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.hemantkarache.skillbridge.planning.ExerciseSelector.Task;
import io.github.hemantkarache.skillbridge.planning.SavedStudyPlan.Entry;
import io.github.hemantkarache.skillbridge.planning.SavedStudyPlan.Sources;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.Completion;
import io.github.hemantkarache.skillbridge.planning.StudyPlanService.Preview;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.HoldReason;

/** Explicit wire format. Never serialize an Approval, a JPA entity or the student's full history. */
record StudyPlanView(long planRev, long progressRev, Sources sources, Instant approvedAt,
		StudyGoalView goal, LocalDate today, long minutesUsedToday, List<Day> days,
		List<Missed> missed, List<Held> unscheduled, List<Done> completed, List<String> gapsWithoutExercises,
		Progress progress, List<String> reviewReasons,
		@JsonInclude(JsonInclude.Include.NON_NULL) StudyActivity activity) {

	record ExerciseView(String taskId, String skill, String title, int minutes, String whySelected,
			String completionCheck, List<String> prerequisites) {
		static ExerciseView of(Task task) {
			var e = task.exercise();
			return new ExerciseView(e.key(), e.skill(), e.title(), e.minutes(), task.whySelected(),
					e.completionCheck(), e.prerequisites());
		}
	}

	record Day(LocalDate date, int availableMinutes, int scheduledMinutes, List<ExerciseView> tasks) {
		static Day of(LocalDate date, int available, List<Task> tasks) {
			var items = tasks.stream().map(ExerciseView::of).toList();
			return new Day(date, available, items.stream().mapToInt(ExerciseView::minutes).sum(), items);
		}
	}

	record Missed(LocalDate scheduledOn, ExerciseView task) {}
	record Held(ExerciseView task, HoldReason reason, List<String> blockedBy) {}
	record Done(ExerciseView task, Instant completedAt, int minutesUsed) {}

	record Progress(int completedCount, int totalCount, Integer percent) {
		static Progress of(int completed, int total) {
			return new Progress(completed, total, total == 0 ? null : (int) Math.round(100.0 * completed / total));
		}
	}

	static StudyPlanView preview(Preview preview) {
		var inputs = preview.approval();
		var schedule = preview.schedule();
		var window = schedule.window();
		var goal = new StudyGoalView(window.targetRole(), window.deadline().toString(),
				window.dailyMinutes(), window.zone().getId(), inputs.sources().goalRev());
		var days = schedule.days().stream().map(day -> Day.of(day.date(), day.availableMinutes(), day.tasks())).toList();
		var held = schedule.unscheduled().stream()
				.map(item -> new Held(ExerciseView.of(item.task()), item.reason(), item.blockedBy())).toList();
		var tasks = schedule.selection().tasks();
		var done = completed(tasks, preview.history());
		return new StudyPlanView(inputs.planRev(), inputs.progressRev(), inputs.sources(), null,
				goal, window.today(), schedule.minutesUsedToday(), days, List.of(), held, done,
				schedule.selection().gapsWithoutExercises(), Progress.of(done.size(), tasks.size()), List.of(), null);
	}

	static StudyPlanView saved(SavedStudyPlan plan, StudyGoal goal, Instant now) {
		var zone = ZoneId.of(goal.getTimeZone());
		var today = LocalDate.ofInstant(now, zone);
		long used = StudyPlanScheduler.minutesUsedOn(today, zone, plan.history());
		int remaining = (int) Math.max(0L, goal.getDailyMinutes() - used);
		var reasons = changes(plan.sources(), plan.current());
		var slots = new TreeMap<LocalDate, List<Task>>();
		var missed = new ArrayList<Missed>();
		if (today.isAfter(goal.getDeadline())) {
			reasons.add("DEADLINE_PASSED");
		} else {
			slots.put(today, new ArrayList<>());
		}
		// Slot order can differ from catalogue order when only a short task fits.
		plan.entries().stream().filter(entry -> entry.scheduledOn() != null)
				.sorted(Comparator.comparing(Entry::scheduledOn).thenComparing(Entry::dayPosition))
				.forEach(entry -> {
					if (entry.scheduledOn().isBefore(today)) {
						missed.add(new Missed(entry.scheduledOn(), ExerciseView.of(entry.task())));
					} else {
						slots.computeIfAbsent(entry.scheduledOn(), date -> new ArrayList<>()).add(entry.task());
					}
				});
		if (!missed.isEmpty()) {
			reasons.add("MISSED_TASKS");
		}
		var days = slots.entrySet().stream().map(slot -> Day.of(slot.getKey(),
				today.equals(slot.getKey()) ? remaining : goal.getDailyMinutes(), slot.getValue())).toList();
		if (days.stream().anyMatch(day -> day.scheduledMinutes() > day.availableMinutes())) {
			reasons.add("OVER_BUDGET");
		}

		var pending = plan.entries().stream().filter(entry -> entry.holdReason() != null).toList();
		Set<String> heldKeys = pending.stream().map(entry -> entry.task().exercise().key()).collect(Collectors.toSet());
		var held = pending.stream().map(entry -> {
			var blockers = entry.holdReason() == HoldReason.BLOCKED
					? entry.task().exercise().prerequisites().stream().filter(heldKeys::contains).toList()
					: List.<String>of();
			return new Held(ExerciseView.of(entry.task()), entry.holdReason(), blockers);
		}).toList();
		if (held.stream().anyMatch(item -> item.reason() == HoldReason.BLOCKED && item.blockedBy().isEmpty())) {
			reasons.add("PREREQUISITE_COMPLETED");
		}
		var done = completed(plan.entries().stream().map(Entry::task).toList(), plan.history());
		return new StudyPlanView(plan.planRev(), plan.progressRev(), plan.sources(), plan.approvedAt(),
				StudyGoalView.from(goal), today, used, days, List.copyOf(missed), held, done, plan.gaps(),
				Progress.of(done.size(), plan.entries().size()), List.copyOf(reasons),
				StudyActivity.from(plan.history(), today, zone));
	}

	private static List<Done> completed(List<Task> tasks, Map<String, Completion> history) {
		return tasks.stream().filter(Task::completed).map(task -> {
			Completion credit = history.get(task.exercise().key());
			return new Done(ExerciseView.of(task), credit.completedAt(), credit.minutesUsed());
		}).toList();
	}

	private static List<String> changes(Sources saved, Sources current) {
		List<String> reasons = new ArrayList<>();
		if (saved.skillRev() != current.skillRev()) {
			reasons.add("SKILLS_CHANGED");
		}
		if (saved.jobRev() != current.jobRev()) {
			reasons.add("JOB_CHANGED");
		}
		if (saved.goalRev() != current.goalRev()) {
			reasons.add("GOAL_CHANGED");
		}
		if (!saved.catalogueRev().equals(current.catalogueRev())) {
			reasons.add("CATALOGUE_CHANGED");
		}
		return reasons;
	}

	@Override
	public String toString() {
		return "StudyPlanView[redacted]";
	}
}
