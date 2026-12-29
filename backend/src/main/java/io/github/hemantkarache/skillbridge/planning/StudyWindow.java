package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;

/** One validated proposal and one reading of the student's local calendar. */
record StudyWindow(String targetRole, LocalDate today, LocalDate deadline, int dailyMinutes, ZoneId zone) {

	static StudyWindow resolve(String targetRole, LocalDate deadline, int dailyMinutes, String timeZone, Clock clock) {
		var invalid = new ArrayList<String>();
		String role = targetRole == null ? "" : targetRole.strip();
		if (!validRole(role)) {
			invalid.add("targetRole");
		}
		ZoneId zone = parseZone(timeZone);
		if (zone == null) {
			invalid.add("timeZone");
		}
		LocalDate today = zone == null ? null : LocalDate.ofInstant(clock.instant(), zone);
		// Never guess the student's local date when the proposed zone is invalid.
		if (deadline == null || deadline.getYear() < 1000 || deadline.getYear() > 9999
				|| (today != null && deadline.isBefore(today))) {
			invalid.add("deadline");
		}
		if (dailyMinutes < 1 || dailyMinutes > 1440) {
			invalid.add("dailyMinutes");
		}
		if (!invalid.isEmpty()) {
			throw new InvalidStudyGoal(invalid);
		}

		return new StudyWindow(role, today, deadline, dailyMinutes, zone);
	}

	private static boolean validRole(String role) {
		return role.codePointCount(0, role.length()) <= 160
				&& role.codePoints().anyMatch(c -> !Character.isWhitespace(c) && !Character.isSpaceChar(c) && c != '\uFEFF')
				&& role.codePoints().noneMatch(c -> Character.isISOControl(c) || Character.getType(c) == Character.SURROGATE
						|| c == '\u2028' || c == '\u2029');
	}

	private static ZoneId parseZone(String input) {
		if (input == null || input.isBlank() || input.length() > 64) {
			return null;
		}
		try {
			return ZoneId.of(input);
		} catch (DateTimeException ex) {
			return null;
		}
	}

	@Override
	public String toString() {
		return "StudyWindow[redacted]";
	}
}
