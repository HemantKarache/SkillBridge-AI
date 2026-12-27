package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;

import io.github.hemantkarache.skillbridge.identity.Account;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "study_goals")
public class StudyGoal {

	@Id
	private Long studentId;

	@MapsId
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Account account;

	@Column(name = "target_role", nullable = false, length = 160)
	private String targetRole;

	@Column(name = "deadline", nullable = false)
	private LocalDate deadline;

	@Column(name = "daily_minutes", nullable = false)
	private short dailyMinutes;

	@Column(name = "time_zone", nullable = false, length = 64)
	private String timeZone;

	@Column(name = "goal_rev", nullable = false)
	private long goalRev;

	protected StudyGoal() {
		// Hibernate can load a saved goal even after its deadline has passed.
	}

	public static StudyGoal create(Account account, String targetRole, LocalDate deadline,
			int dailyMinutes, String timeZone, Clock clock) {
		if (account == null) {
			throw new IllegalArgumentException("Account is required");
		}
		StudyGoal goal = new StudyGoal();
		goal.account = account;
		goal.revise(targetRole, deadline, dailyMinutes, timeZone, clock);
		return goal;
	}

	/** Validate the full proposal before changing any field on a managed entity. */
	public void revise(String targetRole, LocalDate deadline, int dailyMinutes, String timeZone, Clock clock) {
		var invalid = new ArrayList<String>();
		String role = targetRole == null ? "" : targetRole.strip();
		if (!validRole(role)) {
			invalid.add("targetRole");
		}
		ZoneId zone = parseZone(timeZone);
		if (zone == null) {
			invalid.add("timeZone");
		}
		// Never guess the student's local date when the proposed zone is invalid.
		if (deadline == null || deadline.getYear() < 1000 || deadline.getYear() > 9999
				|| (zone != null && deadline.isBefore(LocalDate.ofInstant(clock.instant(), zone)))) {
			invalid.add("deadline");
		}
		if (dailyMinutes < 1 || dailyMinutes > 1440) {
			invalid.add("dailyMinutes");
		}
		if (!invalid.isEmpty()) {
			throw new InvalidStudyGoal(invalid);
		}

		if (role.equals(this.targetRole) && deadline.equals(this.deadline)
				&& dailyMinutes == this.dailyMinutes && zone.getId().equals(this.timeZone)) {
			return;
		}

		// The first proposal takes the revision from zero to one.
		goalRev = Math.incrementExact(goalRev);
		this.targetRole = role;
		this.deadline = deadline;
		this.dailyMinutes = (short) dailyMinutes;
		this.timeZone = zone.getId();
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

	public Long getStudentId() {
		return studentId;
	}

	public String getTargetRole() {
		return targetRole;
	}

	public LocalDate getDeadline() {
		return deadline;
	}

	public int getDailyMinutes() {
		return dailyMinutes;
	}

	public String getTimeZone() {
		return timeZone;
	}

	public long getGoalRev() {
		return goalRev;
	}
}
