package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.LocalDate;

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
		apply(StudyWindow.resolve(targetRole, deadline, dailyMinutes, timeZone, clock));
	}

	boolean changesTime(StudyWindow window) {
		return !window.deadline().equals(deadline) || window.dailyMinutes() != dailyMinutes
				|| !window.zone().getId().equals(timeZone);
	}

	void apply(StudyWindow window) {
		String role = window.targetRole();
		if (role.equals(targetRole) && !changesTime(window)) {
			return;
		}

		// The first proposal takes the revision from zero to one.
		goalRev = Math.incrementExact(goalRev);
		targetRole = role;
		deadline = window.deadline();
		dailyMinutes = (short) window.dailyMinutes();
		timeZone = window.zone().getId();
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
