package io.github.hemantkarache.skillbridge.planning;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import io.github.hemantkarache.skillbridge.catalogue.Exercise;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseCatalogue;
import io.github.hemantkarache.skillbridge.catalogue.SkillName;
import io.github.hemantkarache.skillbridge.comparison.SkillGap;

/** Select plan membership before applying dates, deferrals or daily time limits. */
final class ExerciseSelector {

	private ExerciseSelector() {
	}

	record Task(Exercise exercise, String whySelected, boolean completed) {
	}

	record Selection(boolean needsJobReview, List<Task> tasks, List<String> gapsWithoutExercises) {
		Selection {
			tasks = List.copyOf(tasks);
			gapsWithoutExercises = List.copyOf(gapsWithoutExercises);
		}

		@Override
		public String toString() {
			return "Selection[redacted]";
		}
	}

	static Selection select(ExerciseCatalogue catalogue, SkillGap comparison, Set<String> completedKeys) {
		if (comparison.requiredCount() == 0) {
			return new Selection(true, List.of(), List.of());
		}

		var gaps = new TreeMap<String, String>();
		for (String name : comparison.missingRequired()) {
			var skill = new SkillName(name);
			gaps.putIfAbsent(skill.getKey(), skill.getEnteredName());
		}

		// Walk backwards so all dependants have registered their needs before we visit a parent.
		var neededBy = new HashMap<String, Exercise>();
		var covered = new HashSet<String>();
		var tasks = new ArrayList<Task>();
		for (Exercise exercise : catalogue.dependencyOrder().reversed()) {
			String skillKey = exercise.skillKey();
			boolean direct = gaps.containsKey(skillKey);
			Exercise child = neededBy.get(exercise.key());
			if (!direct && child == null) {
				continue;
			}
			if (direct) {
				covered.add(skillKey);
			}
			boolean completed = completedKeys.contains(exercise.key());
			String reason = direct ? exercise.reason() : child.prerequisiteReason();
			tasks.add(new Task(exercise, reason, completed));

			// Keep credit for finished work without reopening its earlier prerequisites.
			if (!completed) {
				for (String key : exercise.prerequisites()) {
					neededBy.put(key, exercise);
				}
			}
		}
		gaps.keySet().removeAll(covered);
		return new Selection(false, tasks.reversed(), List.copyOf(gaps.values()));
	}
}
