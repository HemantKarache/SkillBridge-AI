package io.github.hemantkarache.skillbridge.planning;

import java.util.List;

/** Report every invalid field without retaining the student's submitted values. */
final class InvalidStudyGoal extends IllegalArgumentException {

	private final List<String> fields;

	InvalidStudyGoal(List<String> fields) {
		super("Invalid study goal");
		this.fields = List.copyOf(fields);
	}

	List<String> fields() {
		return fields;
	}
}
