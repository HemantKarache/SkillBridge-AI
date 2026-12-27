package io.github.hemantkarache.skillbridge.planning;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;

import static io.github.hemantkarache.skillbridge.planning.StudyGoalException.Code.INVALID_REQUEST;
import static io.github.hemantkarache.skillbridge.planning.StudyGoalException.Code.INVALID_REVISION;

/** A complete proposal. StudyGoal checks its values against the local date at save time. */
public record StudyGoalUpdate(String targetRole, LocalDate deadline, int dailyMinutes, String timeZone, long goalRev) {

	private static final Set<String> FIELDS = Set.of("targetRole", "deadline", "dailyMinutes", "timeZone", "goalRev");

	public static StudyGoalUpdate from(Map<String, Object> fields) {
		if (fields == null || !FIELDS.equals(fields.keySet())) {
			throw new StudyGoalException(INVALID_REQUEST);
		}
		long revision = switch (fields.get("goalRev")) {
			case Integer number when number >= 0 -> number.longValue();
			case Long number when number >= 0 -> number;
			case null, default -> throw new StudyGoalException(INVALID_REVISION);
		};

		// Map bad types to invalid values so the domain can report all affected fields together.
		// Zero is never a valid budget. Never truncate a fraction or wrap a large integer.
		int minutes = switch (fields.get("dailyMinutes")) {
			case Integer number -> number;
			case Long number when number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE -> number.intValue();
			case null, default -> 0;
		};
		return new StudyGoalUpdate(text(fields.get("targetRole")), date(fields.get("deadline")),
				minutes, text(fields.get("timeZone")), revision);
	}

	private static String text(Object value) {
		return value instanceof String input ? input : null;
	}

	private static LocalDate date(Object value) {
		if (!(value instanceof String input) || !input.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
			return null;
		}
		try {
			return LocalDate.parse(input);
		} catch (DateTimeParseException invalid) {
			return null;
		}
	}

	@Override
	public String toString() {
		return "StudyGoalUpdate[redacted]";
	}
}
