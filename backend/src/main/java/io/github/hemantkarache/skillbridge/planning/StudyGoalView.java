package io.github.hemantkarache.skillbridge.planning;

/** Only the editable settings and the server revision leave the planning module. */
public record StudyGoalView(String targetRole, String deadline, Integer dailyMinutes, String timeZone, long goalRev) {

	static StudyGoalView empty() {
		return new StudyGoalView(null, null, null, null, 0);
	}

	static StudyGoalView from(StudyGoal goal) {
		return new StudyGoalView(goal.getTargetRole(), goal.getDeadline().toString(), goal.getDailyMinutes(),
				goal.getTimeZone(), goal.getGoalRev());
	}

	@Override
	public String toString() {
		return "StudyGoalView[redacted]";
	}
}
