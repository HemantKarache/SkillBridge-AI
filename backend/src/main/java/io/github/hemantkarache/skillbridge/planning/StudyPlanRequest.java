package io.github.hemantkarache.skillbridge.planning;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.hemantkarache.skillbridge.catalogue.ExerciseReleases;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.InvalidDeferral;

import static io.github.hemantkarache.skillbridge.planning.StudyPlanException.Code.INVALID_REQUEST;

record StudyPlanRequest(StudyGoalUpdate goal, Set<String> deferred) {

	static StudyPlanRequest preview(Map<String, Object> body) {
		if (!Set.of("goal", "deferred").containsAll(body.keySet())) {
			throw new StudyPlanException(INVALID_REQUEST);
		}
		StudyGoalUpdate goal = null;
		if (body.containsKey("goal")) {
			if (!(body.get("goal") instanceof Map<?, ?> fields)) {
				throw new StudyPlanException(INVALID_REQUEST);
			}
			goal = StudyGoalUpdate.from(fields);
		}
		if (!(body.getOrDefault("deferred", List.of()) instanceof List<?> keys)
				|| keys.size() > ExerciseReleases.current().published().size()) {
			throw new InvalidDeferral();
		}
		var unique = new HashSet<String>();
		for (var item : keys) {
			if (!(item instanceof String key) || key.length() > 96 || key.isBlank() || !unique.add(key)) {
				throw new InvalidDeferral();
			}
		}
		return new StudyPlanRequest(goal, Set.copyOf(unique));
	}

	static String previewId(Map<String, Object> body) {
		if (body.size() != 1 || !(body.get("previewId") instanceof String id)
				|| id.length() != 36 || !id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
			throw new StudyPlanException(INVALID_REQUEST);
		}
		return id;
	}

	@Override
	public String toString() {
		return "StudyPlanRequest[redacted]";
	}
}
