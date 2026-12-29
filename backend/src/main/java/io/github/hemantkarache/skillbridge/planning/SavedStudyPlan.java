package io.github.hemantkarache.skillbridge.planning;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import io.github.hemantkarache.skillbridge.planning.ExerciseSelector.Selection;
import io.github.hemantkarache.skillbridge.planning.ExerciseSelector.Task;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.Completion;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.HoldReason;

/** The last approval, including past dates. Reading it must never run the scheduler. */
record SavedStudyPlan(long planRev, long progressRev, Sources sources, Instant approvedAt,
		List<Entry> entries, List<String> gaps, Sources current, Map<String, Completion> history) {

	boolean needsReview() {
		return !current.equals(sources);
	}

	record Sources(long skillRev, long goalRev, long jobRev, String catalogueRev) {
		boolean sameExercises(Sources other) {
			return skillRev == other.skillRev && jobRev == other.jobRev && catalogueRev.equals(other.catalogueRev);
		}
	}

	record Entry(Task task, LocalDate scheduledOn, Integer dayPosition, HoldReason holdReason) {
		Entry {
			if (task.completed() != (scheduledOn == null && holdReason == null)) {
				throw new IllegalStateException("Plan task and completion history disagree");
			}
		}
	}

	SavedStudyPlan {
		entries = List.copyOf(entries);
		gaps = List.copyOf(gaps);
		history = Map.copyOf(history);
	}

	Selection selection() {
		return new Selection(false, entries.stream().map(Entry::task).toList(), gaps);
	}

	Map<String, LocalDate> dates() {
		return entries.stream().filter(entry -> entry.scheduledOn() != null)
				.collect(Collectors.toUnmodifiableMap(entry -> entry.task().exercise().key(), Entry::scheduledOn));
	}

	@Override
	public String toString() {
		return "SavedStudyPlan[redacted]";
	}
}
