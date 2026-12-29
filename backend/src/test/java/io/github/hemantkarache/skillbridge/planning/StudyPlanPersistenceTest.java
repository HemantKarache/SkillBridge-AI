package io.github.hemantkarache.skillbridge.planning;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import io.github.hemantkarache.skillbridge.MySqlTestConfiguration;
import io.github.hemantkarache.skillbridge.comparison.ComparisonService;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.HoldReason;
import io.github.hemantkarache.skillbridge.profile.ProfileService;
import io.github.hemantkarache.skillbridge.profile.ProfileUpdate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static io.github.hemantkarache.skillbridge.planning.StudyPlanException.Code.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
class StudyPlanPersistenceTest {

	private static final Instant FIRST = Instant.parse("2026-12-23T06:00:00.123456789Z");
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
	private static final LocalDate LAST = TODAY.plusDays(2);

	@Autowired private StudyPlanService plans;
	@Autowired private StudyGoalService goals;
	@Autowired private ProfileService profiles;
	@Autowired private ComparisonService comparisons;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private PlatformTransactionManager manager;
	@MockitoBean private Clock clock;

	private final List<Long> students = new ArrayList<>();
	private long id;

	@BeforeEach
	void prepare() {
		assertEquals("skillbridge_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
		when(clock.instant()).thenReturn(FIRST);
		id = student();
	}

	@AfterEach
	void clean() {
		for (long student : students) {
			for (String table : List.of("exercise_completions", "plan_tasks", "plan_gaps", "study_plans",
					"job_skills", "target_jobs", "profile_skills", "study_goals", "profiles", "accounts")) {
				jdbc.update("DELETE FROM " + table + " WHERE student_id = ?", student);
			}
		}
	}

	@Test
	void previewAndCancelLeaveGoalAndPlanUntouched() {
		var preview = plans.preview(id, goal(180), Set.of());
		assertEquals(180, preview.schedule().window().dailyMinutes());
		assertEquals(0L, preview.approval().planRev());
		assertTrue(plans.read(id).isEmpty());
		assertEquals(120, goals.read(id).dailyMinutes().intValue());
		assertEquals(1L, goals.read(id).goalRev());
	}

	@Test
	void restoresThePinnedReleasePositionsReasonsAndUnsupportedLabels() {
		var first = approve();
		assertEquals(first, saved());
		assertEquals(1L, first.planRev());
		assertEquals(0L, first.progressRev());
		assertEquals("exercises-1", first.sources().catalogueRev());
		assertEquals(Instant.parse("2026-12-23T06:00:00.123456Z"), first.approvedAt());
		assertEquals(5, first.entries().size());
		assertEquals(List.of("GraphQL"), first.gaps());
		assertEquals(TODAY, entry("http-rest").scheduledOn());
		assertEquals(2, entry("spring-skills").dayPosition().intValue());
		assertEquals(LAST, entry("react-retry").scheduledOn());
		assertFalse(entry("http-rest").task().whySelected().isBlank());
		assertFalse(first.needsReview());
	}

	@Test
	void replacesSlotsAndAllFourKindsOfHoldWithoutDuplicates() {
		var proposal = plans.preview(id, null, Set.of("http-rest"));
		plans.approve(id, proposal.approval());
		assertEquals(HoldReason.DEFERRED, entry("http-rest").holdReason());
		assertEquals(HoldReason.BLOCKED, entry("spring-skills").holdReason());
		plans.approve(id, plans.preview(id, goal(30), Set.of()).approval());
		assertEquals(HoldReason.TOO_LONG, entry("http-rest").holdReason());
		assertTrue(saved().dates().isEmpty());
		var oneDay = new StudyGoalUpdate("Developer", TODAY, 60, "Asia/Kolkata", 2);
		plans.approve(id, plans.preview(id, oneDay, Set.of()).approval());
		assertEquals(TODAY, entry("http-rest").scheduledOn());
		assertEquals(HoldReason.NO_TIME, entry("spring-skills").holdReason());
		assertEquals(5, saved().entries().size());
		assertEquals(3L, saved().planRev());
	}

	@Test
	void retriesKeepTheFirstTimestampEstimateAndProgressRevision() {
		approve();
		var before = comparisons.compare(id);
		var first = plans.complete(id, "http-rest");
		when(clock.instant()).thenReturn(FIRST.plusSeconds(86400));
		assertEquals(first, plans.complete(id, "http-rest"));
		assertEquals(60, first.minutesUsed());
		assertEquals(1L, saved().progressRev());
		assertEquals(1L, saved().planRev());
		assertTrue(entry("http-rest").task().completed());
		assertNull(entry("http-rest").scheduledOn());
		assertNull(entry("http-rest").dayPosition());
		assertEquals(before, comparisons.compare(id));
		assertEquals("exercises-1", jdbc.queryForObject(
				"SELECT catalogue_rev FROM exercise_completions WHERE student_id = ?", String.class, id));
	}

	@Test
	void missedDayKeepsTwoCompletionsAndCommitsNewBudgetAlongsideThreeRemainingTasks() {
		approve();
		plans.complete(id, "http-rest");
		plans.complete(id, "spring-skills");
		when(clock.instant()).thenReturn(FIRST.plusSeconds(2 * 86400));
		var original = saved();
		var shortfall = plans.preview(id, null, Set.of());
		assertEquals(2, shortfall.moves().size());
		assertEquals(HoldReason.NO_TIME, shortfall.schedule().unscheduled().getFirst().reason());
		assertEquals(original, saved());
		var revision = plans.preview(id, goal(180), Set.of());
		plans.approve(id, revision.approval());
		var stored = saved();
		assertEquals(2L, stored.planRev());
		assertEquals(2L, stored.progressRev());
		assertEquals(2L, stored.sources().goalRev());
		assertEquals(180, goals.read(id).dailyMinutes().intValue());
		assertEquals(3, stored.dates().size());
		assertTrue(stored.dates().values().stream().allMatch(LAST::equals));
		assertEquals(3, entry("react-retry").dayPosition().intValue());
		assertFalse(stored.needsReview());
	}

	@Test
	void anEmptyRebuildRetainsCreditAndChargesWorkFromAFormerPlanToday() {
		approve();
		var completed = plans.complete(id, "http-rest");
		setSkills(0, List.of("React.js", "GraphQL"));
		assertTrue(saved().needsReview());
		var empty = approve();
		assertTrue(empty.entries().isEmpty());
		assertTrue(empty.gaps().isEmpty());
		assertEquals(1L, empty.progressRev());
		assertEquals(completed, plans.complete(id, "http-rest"));
		setSkills(1, List.of());
		var next = plans.preview(id, null, Set.of());
		assertEquals(60, next.schedule().dayOn(TODAY).availableMinutes());
		assertEquals(1, next.schedule().dayOn(TODAY).tasks().size());
		plans.approve(id, next.approval());
		assertEquals(1L, saved().progressRev());
		assertFalse(saved().dates().containsKey("http-rest"));
	}

	@Test
	void aCompletedPrerequisiteStaysInThePlanOnTimeOnlyChanges() {
		approve();
		plans.complete(id, "http-rest");
		var original = entry("http-rest");
		plans.approve(id, plans.preview(id, goal(90), Set.of()).approval());
		assertEquals(original, entry("http-rest"));
		assertEquals(5, saved().entries().size());
	}

	@Test
	void aCompletionInAnotherTabInvalidatesThePreview() {
		approve();
		var old = plans.preview(id, goal(180), Set.of());
		plans.complete(id, "http-rest");
		rejected(PLAN_CONFLICT, () -> plans.approve(id, old.approval()));
		assertEquals(1L, saved().progressRev());
		assertEquals(1L, goals.read(id).goalRev());
		assertTrue(entry("http-rest").task().completed());
	}

	@Test
	void educationAloneKeepsThePlanCurrentButSkillEditsInvalidateIt() {
		approve();
		var old = plans.preview(id, null, Set.of());
		setSkills(0, List.of());
		assertFalse(saved().needsReview());
		setSkills(1, List.of("React"));
		assertTrue(saved().needsReview());
		rejected(PLAN_CONFLICT, () -> plans.approve(id, old.approval()));
		assertEquals(5, saved().entries().size());
	}

	@Test
	void aChangedJobRequiresFreshMembershipAndKeepsTheOldGapsUntilApproval() {
		approve();
		var old = plans.preview(id, null, Set.of());
		jdbc.update("UPDATE target_jobs SET job_rev = 2 WHERE student_id = ?", id);
		jdbc.update("DELETE FROM job_skills WHERE student_id = ? AND skill_key = 'graphql'", id);
		rejected(PLAN_CONFLICT, () -> plans.approve(id, old.approval()));
		assertTrue(saved().needsReview());
		assertEquals(List.of("GraphQL"), saved().gaps());
		assertTrue(approve().gaps().isEmpty());
	}

	@Test
	void rejectAStaleGoalBeforeFirstApproval() {
		var preview = plans.preview(id, null, Set.of());
		goals.save(id, goal(90));
		rejected(PLAN_CONFLICT, () -> plans.approve(id, preview.approval()));
		rejected(PLAN_CONFLICT, () -> plans.preview(id, goal(120), Set.of()));
		assertTrue(plans.read(id).isEmpty());
	}

	@Test
	void aChangedLocalDayRejectsApprovalEvenBeforeUtcMidnight() {
		when(clock.instant()).thenReturn(Instant.parse("2026-12-23T18:29:59Z"));
		var preview = plans.preview(id, goal(180), Set.of());
		when(clock.instant()).thenReturn(Instant.parse("2026-12-23T18:30:00Z"));
		rejected(PLAN_CONFLICT, () -> plans.approve(id, preview.approval()));
		assertTrue(plans.read(id).isEmpty());
		assertEquals(1L, goals.read(id).goalRev());
	}

	@Test
	void directGoalChangesCannotBypassAnExistingPlan() {
		approve();
		assertEquals(1L, goals.save(id, goal(120)).goalRev());
		for (var edit : List.of(goal(90), new StudyGoalUpdate("Developer", TODAY, 120, "Asia/Kolkata", 1),
				new StudyGoalUpdate("Developer", LAST, 120, "UTC", 1))) {
			var failure = assertThrows(StudyGoalException.class, () -> goals.save(id, edit));
			assertEquals(StudyGoalException.Code.PLAN_PREVIEW_REQUIRED, failure.code());
			assertEquals(1L, goals.read(id).goalRev());
		}
		assertFalse(saved().needsReview());
	}

	@Test
	void aStudentCannotUseAnotherApprovalOrCompleteAnotherStudentsTask() {
		long other = student();
		var preview = plans.preview(id, null, Set.of());
		rejected(PLAN_CONFLICT, () -> plans.approve(other, preview.approval()));
		plans.approve(id, preview.approval());
		assertTrue(plans.read(other).isEmpty());
		rejected(TASK_NOT_FOUND, () -> plans.complete(other, "http-rest"));
		rejected(TASK_NOT_FOUND, () -> plans.complete(id, "java-distinct"));
		plans.complete(id, "http-rest");
		var second = plans.approve(other, plans.preview(other, null, Set.of()).approval());
		assertEquals(0L, second.progressRev());
		assertEquals(5, second.dates().size());
		assertEquals(1L, saved().progressRev());
	}

	@Test
	void requireAConfirmedRequirementAndASavedGoal() {
		jdbc.update("UPDATE job_skills SET importance = 'PREFERRED' WHERE student_id = ?", id);
		rejected(JOB_REVIEW_REQUIRED, () -> plans.preview(id, null, Set.of()));
		jdbc.update("DELETE FROM job_skills WHERE student_id = ?", id);
		jdbc.update("DELETE FROM target_jobs WHERE student_id = ?", id);
		rejected(JOB_REVIEW_REQUIRED, () -> plans.preview(id, null, Set.of()));
		jdbc.update("DELETE FROM study_goals WHERE student_id = ?", id);
		rejected(GOAL_REQUIRED, () -> plans.preview(id, null, Set.of()));
		assertTrue(plans.read(id).isEmpty());
	}

	@Test
	void expiredPlansStillLoadAndCanBeRenewedByPreview() {
		var old = approve();
		when(clock.instant()).thenReturn(FIRST.plusSeconds(4 * 86400));
		assertEquals(old, saved());
		assertThrows(InvalidStudyGoal.class, () -> plans.preview(id, null, Set.of()));
		var renewal = new StudyGoalUpdate("Developer", LAST.plusDays(5), 120, "Asia/Kolkata", 1);
		var result = plans.approve(id, plans.preview(id, renewal, Set.of()).approval());
		assertEquals(2L, result.sources().goalRev());
		assertEquals(TODAY.plusDays(4), result.dates().get("http-rest"));
	}

	@Test
	void onlyOneOfTwoConcurrentFirstApprovalsSucceeds() throws Exception {
		var request = plans.preview(id, null, Set.of()).approval();
		var outcomes = race(() -> {
			try {
				plans.approve(id, request);
				return true;
			} catch (StudyPlanException failure) {
				assertEquals(PLAN_CONFLICT, failure.code());
				return false;
			}
		});
		assertEquals(Set.of(true, false), Set.copyOf(outcomes));
		assertEquals(1L, saved().planRev());
	}

	@Test
	void concurrentCompletionsCreditOnlyOnce() throws Exception {
		approve();
		var results = race(() -> plans.complete(id, "http-rest"));
		assertEquals(results.getFirst(), results.getLast());
		assertEquals(1L, saved().progressRev());
		assertEquals(60L, plans.preview(id, null, Set.of()).schedule().minutesUsedToday());
	}

	@Test
	void lateConstraintFailureRollsBackApprovalSettingsSlotsAndProgress() {
		var original = approve();
		var request = plans.preview(id, goal(180), Set.of()).approval();
		sqlError(1062, () -> new TransactionTemplate(manager).executeWithoutResult(status -> {
			plans.approve(id, request);
			plans.complete(id, "http-rest");
			jdbc.update("INSERT INTO plan_gaps VALUES (?, 'graphql', 'Duplicate')", id);
		}));
		assertEquals(original, saved());
		assertEquals(1L, goals.read(id).goalRev());
		assertEquals(0L, plans.preview(id, null, Set.of()).schedule().minutesUsedToday());
	}

	@Test
	void mysqlEnforcesPlacementAndUniqueDailyPositions() {
		approve();
		sqlError(1062, () -> jdbc.update("INSERT INTO plan_tasks VALUES (?, 'extra', 'Test', ?, 1, NULL)", id, TODAY));
		String update = "UPDATE plan_tasks SET %s WHERE student_id = ? AND exercise_key = 'http-rest'";
		for (String invalid : List.of("day_position = NULL", "day_position = 0", "scheduled_on = NULL",
				"hold_reason = 'DEFERRED'", "day_position = NULL, scheduled_on = NULL, hold_reason = 'UNKNOWN'")) {
			sqlError(3819, () -> jdbc.update(update.formatted(invalid), id));
		}
	}

	@Test
	void mysqlRejectsMissingParentsAndInvalidRevisionsAndEstimates() {
		sqlError(1452, () -> jdbc.update("""
				INSERT INTO exercise_completions VALUES (?, 'http-rest', 'exercises-1', UTC_TIMESTAMP(6), 60)
				""", id));
		approve();
		sqlError(1451, () -> jdbc.update("DELETE FROM study_goals WHERE student_id = ?", id));
		sqlError(3819, () -> jdbc.update("UPDATE study_plans SET plan_rev = 0 WHERE student_id = ?", id));
		sqlError(3819, () -> jdbc.update("""
				INSERT INTO exercise_completions VALUES (?, 'http-rest', 'exercises-1', UTC_TIMESTAMP(6), 0)
				""", id));
	}

	private long student() {
		String email = UUID.randomUUID() + "@example.test";
		jdbc.update("INSERT INTO accounts VALUES (NULL, ?, 'fixture', UTC_TIMESTAMP(6))", email);
		long student = jdbc.queryForObject("SELECT student_id FROM accounts WHERE email_key = ?", Long.class, email);
		students.add(student);
		jdbc.update("INSERT INTO profiles VALUES (?, NULL, 0, 0)", student);
		jdbc.update("INSERT INTO study_goals VALUES (?, 'Developer', ?, 120, 'Asia/Kolkata', 1)", student, LAST);
		jdbc.update("INSERT INTO target_jobs VALUES (?, 'Developer', 1, UTC_TIMESTAMP(6))", student);
		jdbc.update("INSERT INTO job_skills VALUES (?, 'react', 'React.js', 'REQUIRED'), (?, 'graphql', 'GraphQL', 'REQUIRED')",
				student, student);
		return student;
	}

	private void setSkills(long revision, List<String> skills) {
		profiles.update(id, new ProfileUpdate(Map.of("profileRev", revision, "skills", skills, "education", "B.E.")));
	}

	private StudyGoalUpdate goal(int minutes) {
		return new StudyGoalUpdate("Developer", LAST, minutes, "Asia/Kolkata", 1);
	}

	private SavedStudyPlan approve() {
		return plans.approve(id, plans.preview(id, null, Set.of()).approval());
	}

	private SavedStudyPlan saved() {
		return plans.read(id).orElseThrow();
	}

	private SavedStudyPlan.Entry entry(String key) {
		return saved().entries().stream().filter(item -> item.task().exercise().key().equals(key))
				.findFirst().orElseThrow();
	}

	private static void rejected(StudyPlanException.Code code, Runnable work) {
		assertEquals(code, assertThrows(StudyPlanException.class, work::run).code());
	}

	private static void sqlError(int code, Runnable work) {
		var failure = assertThrows(DataAccessException.class, work::run);
		assertEquals(code, ((SQLException) failure.getMostSpecificCause()).getErrorCode());
	}

	private static <T> List<T> race(Callable<T> work) throws Exception {
		var start = new CyclicBarrier(2);
		Callable<T> contender = () -> {
			start.await(10, TimeUnit.SECONDS);
			return work.call();
		};
		try (var workers = Executors.newFixedThreadPool(2)) {
			var first = workers.submit(contender);
			var second = workers.submit(contender);
			return List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
		}
	}
}
