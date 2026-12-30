package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.github.hemantkarache.skillbridge.catalogue.ExerciseRelease;
import io.github.hemantkarache.skillbridge.comparison.ComparisonService;
import io.github.hemantkarache.skillbridge.identity.StudentAccountLock;
import io.github.hemantkarache.skillbridge.planning.SavedStudyPlan.Sources;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.Completion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static io.github.hemantkarache.skillbridge.planning.StudyPlanException.Code.*;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class StudyPlanService {

	/** Internal only. A web adapter must derive the owner from the signed-in session. */
	record Approval(long studentId, Sources sources, long planRev, long progressRev, LocalDate today,
			StudyGoalUpdate goal, Set<String> deferred) {
		Approval {
			deferred = Set.copyOf(deferred);
		}

		@Override
		public String toString() {
			return "Approval[redacted]";
		}
	}

	record Preview(Approval approval, StudySchedule schedule, List<StudySchedule.Move> moves,
			Map<String, Completion> history) {
		@Override
		public String toString() {
			return "Preview[redacted]";
		}
	}

	private final StudentAccountLock accounts;
	private final StudyGoalRepository goals;
	private final StudyPlanRepository plans;
	private final ComparisonService comparisons;
	private final ExerciseRelease release;
	private final Clock clock;

	StudyPlanService(StudentAccountLock accounts, StudyGoalRepository goals, StudyPlanRepository plans,
			ComparisonService comparisons, ExerciseRelease release, Clock clock) {
		this.accounts = accounts;
		this.goals = goals;
		this.plans = plans;
		this.comparisons = comparisons;
		this.release = release;
		this.clock = clock;
	}

	// A saved plan only needs the latest revision label. Its exercises come from its pinned release.
	private Sources sources(long studentId) {
		return plans.sources(studentId, release.revision());
	}

	Optional<SavedStudyPlan> read(long studentId) {
		return plans.find(studentId, sources(studentId), plans.history(studentId));
	}

	// Read the goal in the same transaction as its slots, even when the deadline has passed.
	Optional<StudyPlanView> current(long studentId) {
		return read(studentId).map(saved -> view(studentId, saved, now()));
	}

	@Transactional
	StudyPlanView approveAndRead(long studentId, Approval request) {
		var saved = approve(studentId, request);
		return view(studentId, saved, saved.approvedAt());
	}

	private StudyPlanView view(long studentId, SavedStudyPlan saved, Instant at) {
		var goal = goals.findById(studentId).orElseThrow(() -> new StudyPlanException(GOAL_REQUIRED));
		return StudyPlanView.saved(saved, goal, at);
	}

	/** Null proposal reuses the saved goal. Deferrals are the entire desired set. */
	Preview preview(long studentId, StudyGoalUpdate proposal, Set<String> deferred) {
		return calculate(studentId, proposal, deferred, null, now());
	}

	@Transactional
	SavedStudyPlan approve(long studentId, Approval request) {
		lock(studentId);
		Instant now = now();
		// Derive slots, estimates and completion state again from the locked student's data.
		Preview fresh = calculate(studentId, request.goal(), request.deferred(), request, now);
		StudySchedule schedule = fresh.schedule();
		var goal = goals.findById(studentId).orElseThrow(() -> new StudyPlanException(GOAL_REQUIRED));
		goal.apply(schedule.window());
		// Make the managed goal's revision visible to JDBC in this same transaction.
		goals.flush();
		Sources updated = sources(studentId);
		plans.replace(studentId, request.planRev(), updated, now, schedule);
		return plans.find(studentId, updated, fresh.history()).orElseThrow();
	}

	private Preview calculate(long studentId, StudyGoalUpdate proposal, Set<String> deferred,
			Approval expected, Instant now) {
		Sources current = sources(studentId);
		var history = plans.history(studentId);
		var saved = plans.find(studentId, current, history);
		long planRev = saved.map(SavedStudyPlan::planRev).orElse(0L);
		long progressRev = saved.map(SavedStudyPlan::progressRev).orElse(0L);

		// Check the preview day before validating its deadline. Yesterday's approval is a conflict.
		if (expected != null && (expected.studentId() != studentId || !expected.sources().equals(current)
				|| expected.planRev() != planRev || expected.progressRev() != progressRev
				|| !expected.today().equals(LocalDate.ofInstant(now, ZoneId.of(proposal.timeZone()))))) {
			throw new StudyPlanException(PLAN_CONFLICT);
		}
		if (current.goalRev() == 0) {
			throw new StudyPlanException(GOAL_REQUIRED);
		}
		if (current.jobRev() == 0) {
			throw new StudyPlanException(JOB_REVIEW_REQUIRED);
		}
		if (proposal == null) {
			var goal = goals.findById(studentId).orElseThrow();
			proposal = new StudyGoalUpdate(goal.getTargetRole(), goal.getDeadline(), goal.getDailyMinutes(),
					goal.getTimeZone(), goal.getGoalRev());
		}
		if (proposal.goalRev() != current.goalRev()) {
			throw new StudyPlanException(PLAN_CONFLICT);
		}

		var catalogue = release.catalogue();
		var scheduler = new StudyPlanScheduler(catalogue, proposal, history, Clock.fixed(now, ZoneOffset.UTC));
		StudySchedule schedule;
		if (saved.isPresent() && saved.get().sources().sameExercises(current)) {
			var previous = saved.get();
			schedule = scheduler.reschedule(previous.sources().catalogueRev(), previous.selection(), deferred);
		} else {
			schedule = scheduler.preview(comparisons.compare(studentId), deferred);
			if (schedule.selection().needsJobReview()) {
				throw new StudyPlanException(JOB_REVIEW_REQUIRED);
			}
		}

		// Retain only the validated, bounded settings shown to the student.
		var window = schedule.window();
		var settings = new StudyGoalUpdate(window.targetRole(), window.deadline(), window.dailyMinutes(),
				window.zone().getId(), current.goalRev());
		var approval = new Approval(studentId, current, planRev, progressRev, window.today(), settings, deferred);
		var moves = schedule.movesFrom(saved.map(SavedStudyPlan::dates).orElse(Map.of()));
		return new Preview(approval, schedule, moves, history);
	}

	@Transactional
	Completion complete(long studentId, String exerciseKey) {
		lock(studentId);
		var history = plans.history(studentId);
		// A retry can arrive after the plan has changed and the exercise has left it.
		Completion recorded = history.get(exerciseKey);
		if (recorded != null) {
			return recorded;
		}
		var plan = plans.find(studentId, sources(studentId), history)
				.orElseThrow(() -> new StudyPlanException(TASK_NOT_FOUND));
		var exercise = plan.entries().stream().map(entry -> entry.task().exercise())
				.filter(item -> item.key().equals(exerciseKey)).findFirst()
				.orElseThrow(() -> new StudyPlanException(TASK_NOT_FOUND));
		var completion = new Completion(now(), exercise.minutes());
		plans.recordCompletion(studentId, exerciseKey, plan.sources().catalogueRev(), completion);
		return completion;
	}

	private void lock(long studentId) {
		if (!accounts.lock(studentId)) {
			throw new StudyPlanException(ACCOUNT_NOT_FOUND);
		}
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
