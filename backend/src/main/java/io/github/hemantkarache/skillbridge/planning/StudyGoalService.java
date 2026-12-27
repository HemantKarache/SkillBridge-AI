package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;

import io.github.hemantkarache.skillbridge.identity.Account;
import io.github.hemantkarache.skillbridge.identity.StudentAccountLock;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static io.github.hemantkarache.skillbridge.planning.StudyGoalException.Code.ACCOUNT_NOT_FOUND;
import static io.github.hemantkarache.skillbridge.planning.StudyGoalException.Code.GOAL_CONFLICT;

@Service
public class StudyGoalService {

	private final StudyGoalRepository goals;
	private final StudentAccountLock accounts;
	private final EntityManager entities;
	private final Clock clock;

	public StudyGoalService(StudyGoalRepository goals, StudentAccountLock accounts, EntityManager entities, Clock clock) {
		this.goals = goals;
		this.accounts = accounts;
		this.entities = entities;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public StudyGoalView read(long studentId) {
		return goals.findById(studentId).map(StudyGoalView::from).orElseGet(StudyGoalView::empty);
	}

	@Transactional
	public StudyGoalView save(long studentId, StudyGoalUpdate update) {
		// The account exists even when two sessions are racing to create the first goal.
		if (!accounts.lock(studentId)) {
			throw new StudyGoalException(ACCOUNT_NOT_FOUND);
		}
		StudyGoal goal = goals.findById(studentId).orElse(null);
		long current = goal == null ? 0 : goal.getGoalRev();
		if (current != update.goalRev()) {
			throw new StudyGoalException(GOAL_CONFLICT);
		}

		if (goal == null) {
			Account owner = entities.getReference(Account.class, studentId);
			goal = goals.save(StudyGoal.create(owner, update.targetRole(), update.deadline(),
					update.dailyMinutes(), update.timeZone(), clock));
		} else {
			goal.revise(update.targetRole(), update.deadline(), update.dailyMinutes(), update.timeZone(), clock);
		}
		return StudyGoalView.from(goal);
	}
}
