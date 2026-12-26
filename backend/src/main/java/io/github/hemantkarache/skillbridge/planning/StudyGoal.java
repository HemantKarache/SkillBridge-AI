package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;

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
		String role = validateRole(targetRole);
		ZoneId zone = validateZone(timeZone);
		if (deadline == null || deadline.getYear() < 1000 || deadline.getYear() > 9999) {
			throw new IllegalArgumentException("A valid study deadline is required");
		}
		if (deadline.isBefore(LocalDate.ofInstant(clock.instant(), zone))) {
			throw new IllegalArgumentException("Deadline must be today or later in the student's time zone");
		}
		// Check the original int before narrowing to the SMALLINT column.
		if (dailyMinutes < 1 || dailyMinutes > 1440) {
			throw new IllegalArgumentException("Daily minutes must be between 1 and 1440");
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

	private static String validateRole(String input) {
		String role = input == null ? "" : input.strip();
		if (role.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\uFEFF')) {
			throw new IllegalArgumentException("Target role is required");
		}
		if (role.codePointCount(0, role.length()) > 160) {
			throw new IllegalArgumentException("Target role exceeds 160 characters");
		}
		return role;
	}

	private static ZoneId validateZone(String input) {
		if (input == null || input.isBlank() || input.length() > 64) {
			throw new IllegalArgumentException("A time zone of up to 64 characters is required");
		}
		try {
			return ZoneId.of(input);
		} catch (DateTimeException ex) {
			throw new IllegalArgumentException("Unknown time zone", ex);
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
