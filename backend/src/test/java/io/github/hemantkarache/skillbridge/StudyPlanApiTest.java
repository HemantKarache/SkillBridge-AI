package io.github.hemantkarache.skillbridge;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.hemantkarache.skillbridge.catalogue.Exercise;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseRelease;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseReleases;
import io.github.hemantkarache.skillbridge.identity.StudentRegistrationService;
import io.github.hemantkarache.skillbridge.planning.StudyPlanController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {"server.address=127.0.0.1", "server.servlet.session.cookie.secure=false"})
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class StudyPlanApiTest {

	private static final String PLAN = "/api/me/plan";
	private static final String PREVIEW = PLAN + "/preview";
	private static final String COMPLETE = PLAN + "/tasks/http-rest/completion";
	private static final String GOAL = "/api/me/goal";
	private static final String JOB = "/api/me/job";
	private static final String PROFILE = "/api/me/profile";
	private static final Instant START = Instant.parse("2026-12-23T06:00:00.123456Z");
	private static final String PHRASE = "Fictional student phrase";

	@LocalServerPort private int port;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private JsonMapper json;
	@Autowired private StudentRegistrationService registration;
	@MockitoBean private Clock clock;
	@MockitoBean private ExerciseRelease release;
	private long studentId;

	private final HttpClient client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY)
			.version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10)).build();
	private final String email = UUID.randomUUID() + "@example.test";
	private final Browser student = new Browser();

	@BeforeEach
	void prepare() throws Exception {
		assertEquals("skillbridge_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
		when(clock.instant()).thenReturn(START);
		when(release.revision()).thenReturn(ExerciseReleases.CURRENT.revision());
		when(release.catalogue()).thenReturn(ExerciseReleases.current());
		studentId = registration.register(email, PHRASE);
		student.login(email);
	}

	@AfterEach
	void closeClient() {
		client.close();
	}

	@Test
	void allFourRoutesRequireASessionEvenWithAnAnonymousCsrfToken() throws Exception {
		var guest = new Browser();
		guest.refresh();
		error(guest.get(PLAN, 401), "AUTHENTICATION_REQUIRED");
		error(guest.post(PREVIEW, Map.of(), 401), "AUTHENTICATION_REQUIRED");
		error(guest.put(PLAN, Map.of(), 401), "AUTHENTICATION_REQUIRED");
		error(guest.put(COMPLETE, Map.of(), 401), "AUTHENTICATION_REQUIRED");
	}

	@Test
	void eachWriteRequiresTheCsrfHeader() throws Exception {
		student.token = null;
		error(student.post(PREVIEW, Map.of(), 403), "INVALID_CSRF_TOKEN");
		error(student.put(PLAN, Map.of(), 403), "INVALID_CSRF_TOKEN");
		error(student.put(COMPLETE, Map.of(), 403), "INVALID_CSRF_TOKEN");
	}

	@Test
	void missingGoalMissingJobAndPreferredOnlyJobsExplainWhatToFix() throws Exception {
		assertTrue(current().isNull());
		error(student.post(PREVIEW, Map.of(), 409), "GOAL_REQUIRED");
		student.put(GOAL, goal(120, 0), 201);
		error(student.post(PREVIEW, Map.of(), 409), "JOB_REVIEW_REQUIRED");
		student.put(JOB, job(0, "PREFERRED"), 201);
		error(student.post(PREVIEW, Map.of(), 409), "JOB_REVIEW_REQUIRED");
		assertTrue(current().isNull());
	}

	@Test
	void aPreviewShowsOrderedTasksAndUnsupportedSkillsWithoutSavingAnything() throws Exception {
		setupPlanInputs();
		var result = preview(Map.of("goal", goal(180, 1)));
		var plan = result.get("plan");
		assertFalse(result.has("studentId"));
		assertFalse(plan.has("studentId"));
		assertFalse(plan.has("description"));
		assertFalse(plan.has("history"));
		assertFalse(plan.has("activity"));
		assertEquals(0, plan.get("planRev").asInt());
		assertEquals(1, plan.get("sources").get("jobRev").asInt());
		assertEquals("Asia/Kolkata", plan.get("goal").get("timeZone").asString());
		assertTrue(plan.get("approvedAt").isNull());
		var day = plan.get("days").get(0);
		assertEquals(180, day.get("scheduledMinutes").asInt());
		assertEquals(180, day.get("availableMinutes").asInt());
		var task = day.get("tasks").get(0);
		assertEquals("http-rest", task.get("taskId").asString());
		assertEquals("REST APIs", task.get("skill").asString());
		assertEquals(60, task.get("minutes").asInt());
		assertFalse(task.get("whySelected").asString().isBlank());
		assertFalse(task.get("completionCheck").asString().isBlank());
		assertEquals("spring-skills", day.get("tasks").get(1).get("taskId").asString());
		assertEquals("GraphQL", plan.get("gapsWithoutExercises").get(0).asString());
		assertEquals(5, plan.get("progress").get("totalCount").asInt());
		assertTrue(current().isNull());
		assertEquals(120, student.get(GOAL, 200).get("dailyMinutes").asInt());
	}

	@Test
	void approvalSurvivesLogoutButASecondSessionNeedsItsOwnPreview() throws Exception {
		setupPlanInputs();
		var approved = create();
		assertEquals(1, approved.get("planRev").asInt());
		assertEquals(START, Instant.parse(approved.get("approvedAt").asString()));
		var old = confirm(preview(Map.of()));
		student.send("DELETE", "/api/session", null, 204);
		student.login(email);
		assertEquals(approved, current());
		error(student.put(PLAN, old, 409), "PLAN_CONFLICT");
	}

	@Test
	void twoTabsCanReviewDifferentSettingsAndOnlyOneCanApprove() throws Exception {
		setupPlanInputs();
		var first = confirm(preview(Map.of("goal", goal(180, 1))));
		var second = confirm(preview(Map.of("goal", goal(60, 1))));
		var saved = student.put(PLAN, first, 201).get("plan");
		error(student.put(PLAN, second, 409), "PLAN_CONFLICT");
		error(student.put(PLAN, first, 409), "PLAN_CONFLICT");
		assertEquals(180, saved.get("goal").get("dailyMinutes").asInt());
		assertEquals(2, saved.get("sources").get("goalRev").asInt());
		assertEquals(saved, current());
	}

	@Test
	void evictedPreviewAsksForARefreshWithoutTouchingNewerProposals() throws Exception {
		setupPlanInputs();
		var old = confirm(preview(Map.of()));
		for (int i = 0; i < 7; i++) {
			preview(Map.of());
		}
		var last = confirm(preview(Map.of()));
		error(student.put(PLAN, old, 409), "PLAN_CONFLICT");
		student.put(PLAN, last, 201);
	}

	@Test
	void previewIdsAndTasksStayPrivateEvenWhenInputRevisionsCoincide() throws Exception {
		setupPlanInputs();
		var second = new Browser();
		String other = UUID.randomUUID() + "@example.test";
		registration.register(other, PHRASE);
		second.login(other);
		second.put(GOAL, goal(120, 0), 201);
		second.put(JOB, job(0, "REQUIRED"), 201);
		var request = confirm(preview(Map.of()));
		error(second.put(PLAN, request, 409), "PLAN_CONFLICT");
		student.put(PLAN, request, 201);
		error(second.put(COMPLETE, Map.of(), 404), "TASK_NOT_FOUND");
		assertTrue(second.get(PLAN, 200).get("plan").isNull());
		assertEquals(0, current().get("progressRev").asInt());
		student.put(COMPLETE, Map.of(), 200);
		var ownPreview = second.post(PREVIEW, Map.of(), 200);
		var otherPlan = second.put(PLAN, confirm(ownPreview), 201).get("plan");
		assertTrue(otherPlan.get("activity").get("days").get(6).get("exercises").isEmpty());
		assertEquals(0, otherPlan.get("activity").get("longestStreak").asInt());
		assertEquals(1, current().get("activity").get("currentStreak").asInt());
	}

	@Test
	void completingTwiceKeepsTheOriginalReceiptAndDoesNotAddSkills() throws Exception {
		setupPlanInputs();
		create();
		var profile = student.get(PROFILE, 200);
		var receipt = student.put(COMPLETE, Map.of(), 200);
		when(clock.instant()).thenReturn(START.plusSeconds(15));
		assertEquals(receipt, student.put(COMPLETE, Map.of(), 200));
		assertEquals(START, Instant.parse(receipt.get("completedAt").asString()));
		assertEquals(60, receipt.get("minutesUsed").asInt());
		var plan = current();
		assertEquals(1, plan.get("progressRev").asInt());
		assertEquals(1, plan.get("completed").size());
		assertEquals(20, plan.get("progress").get("percent").asInt());
		assertEquals(60, plan.get("minutesUsedToday").asInt());
		assertEquals(60, plan.get("days").get(0).get("availableMinutes").asInt());
		assertEquals(profile, student.get(PROFILE, 200));
	}

	@Test
	void aCompletionInvalidatesAnOpenPreviewAndPreservesTheGoal() throws Exception {
		setupPlanInputs();
		create();
		var pending = confirm(preview(Map.of("goal", goal(180, 1))));
		student.put(COMPLETE, Map.of(), 200);
		error(student.put(PLAN, pending, 409), "PLAN_CONFLICT");
		assertEquals(120, current().get("goal").get("dailyMinutes").asInt());
		assertEquals(1, current().get("progressRev").asInt());
	}

	@Test
	void localMidnightRequiresANewPreviewEvenOnTheSameUtcDate() throws Exception {
		setupPlanInputs();
		var draft = confirm(preview(Map.of()));
		when(clock.instant()).thenReturn(Instant.parse("2026-12-23T18:30:00Z"));
		error(student.put(PLAN, draft, 409), "PLAN_CONFLICT");
		assertTrue(current().isNull());
		assertEquals("2026-12-24", preview(Map.of()).get("plan").get("today").asString());
	}

	@Test
	void missedWorkMovesOnlyOnApprovalAndTwoEarlierCompletionsStayCredited() throws Exception {
		setupPlanInputs();
		create();
		student.put(COMPLETE, Map.of(), 200);
		student.put(PLAN + "/tasks/spring-skills/completion", Map.of(), 200);
		when(clock.instant()).thenReturn(START.plusSeconds(2 * 86400));
		var original = current();
		assertEquals(2, original.get("missed").size());
		var activity = original.get("activity");
		assertEquals(0, activity.get("currentStreak").asInt());
		assertEquals(1, activity.get("longestStreak").asInt());
		assertEquals(2, activity.get("days").get(4).get("exercises").size());
		assertEquals("MISSED_TASKS", original.get("reviewReasons").get(0).asString());
		var tight = preview(Map.of());
		assertEquals(2, tight.get("moves").size());
		assertEquals("NO_TIME", tight.get("plan").get("unscheduled").get(0).get("reason").asString());
		assertEquals(original, current());
		var revised = preview(Map.of("goal", goal(180, 1)));
		assertEquals(original, current());
		var approved = student.put(PLAN, confirm(revised), 200).get("plan");
		assertEquals(2, approved.get("planRev").asInt());
		assertEquals(2, approved.get("completed").size());
		assertEquals(activity, approved.get("activity"));
		assertEquals(40, approved.get("progress").get("percent").asInt());
		assertEquals(180, approved.get("days").get(0).get("scheduledMinutes").asInt());
		assertTrue(approved.get("unscheduled").isEmpty());
		assertEquals(approved, current());
	}

	@Test
	void deferredTasksAndTheirBlockersSurviveApprovalAndCanBeReleased() throws Exception {
		setupPlanInputs();
		var first = preview(Map.of("deferred", List.of("http-rest")));
		var held = first.get("plan").get("unscheduled");
		assertEquals("DEFERRED", held.get(0).get("reason").asString());
		assertEquals("BLOCKED", held.get(1).get("reason").asString());
		assertEquals("http-rest", held.get(1).get("blockedBy").get(0).asString());
		student.put(PLAN, confirm(first), 201);
		assertEquals(held, current().get("unscheduled"));
		assertEquals(5, current().get("progress").get("totalCount").asInt());
		var release = preview(Map.of("deferred", List.of()));
		assertTrue(release.get("plan").get("unscheduled").isEmpty());
		assertEquals(held, current().get("unscheduled"));
	}

	@Test
	void aShortBudgetExplainsWhyEvenTheFirstTaskCannotFit() throws Exception {
		setupPlanInputs();
		var small = preview(Map.of("goal", goal(30, 1))).get("plan");
		assertEquals("TOO_LONG", small.get("unscheduled").get(0).get("reason").asString());
		assertEquals(0, small.get("days").get(0).get("scheduledMinutes").asInt());
	}

	@Test
	void changedSkillsInvalidateThePreviewAndUncataloguedGapsNeverInflateProgress() throws Exception {
		setupPlanInputs();
		create();
		var draft = confirm(preview(Map.of()));
		student.put(PROFILE, Map.of("education", "BE", "skills", List.of("React"), "profileRev", 0), 200);
		error(student.put(PLAN, draft, 409), "PLAN_CONFLICT");
		assertEquals("SKILLS_CHANGED", current().get("reviewReasons").get(0).asString());
		var updated = preview(Map.of()).get("plan");
		assertTrue(updated.get("progress").get("percent").isNull());
		assertEquals(0, updated.get("progress").get("totalCount").asInt());
		assertEquals("GraphQL", updated.get("gapsWithoutExercises").get(0).asString());
		assertEquals(5, current().get("progress").get("totalCount").asInt());
	}

	@Test
	void anExpiredPlanCanBeReadAndRenewedWithANewDeadline() throws Exception {
		setupPlanInputs();
		create();
		when(clock.instant()).thenReturn(START.plusSeconds(3 * 86400));
		var expired = current();
		assertTrue(expired.get("days").isEmpty());
		assertEquals("DEADLINE_PASSED", expired.get("reviewReasons").get(0).asString());
		var failure = student.post(PREVIEW, Map.of(), 400);
		error(failure, "INVALID_GOAL");
		assertEquals("deadline", failure.get("fields").get(0).asString());
		var next = Map.of("targetRole", "Developer", "deadline", "2027-01-02",
				"dailyMinutes", 120, "timeZone", "UTC", "goalRev", 1);
		var renewed = student.put(PLAN, confirm(preview(Map.of("goal", next))), 200);
		assertTrue(renewed.get("plan").get("reviewReasons").isEmpty());
		assertEquals("UTC", current().get("goal").get("timeZone").asString());
	}

	@Test
	void invalidProposalsReportFieldsAndRejectWrongRevisionsAndShapes() throws Exception {
		setupPlanInputs();
		var bad = Map.of("targetRole", "", "deadline", "2027-02-29", "dailyMinutes", 10.5,
				"timeZone", "Unknown/Zone", "goalRev", 1);
		var response = student.post(PREVIEW, Map.of("goal", bad), 400);
		error(response, "INVALID_GOAL");
		assertEquals(4, response.get("fields").size());
		error(student.post(PREVIEW, Map.of("goal", goal(120, "1")), 400), "INVALID_REVISION");
		error(student.post(PREVIEW, Map.of("goal", goal(120, 2)), 409), "PLAN_CONFLICT");
		error(student.post(PREVIEW, Map.of("goal", List.of()), 400), "INVALID_REQUEST");
		error(student.post(PREVIEW, Map.of("goal", Map.of("dailyMinutes", 60)), 400), "INVALID_REQUEST");
		error(student.send("POST", PREVIEW, "{", 400), "INVALID_REQUEST");
		error(student.send("POST", PREVIEW, "[]", 400), "INVALID_REQUEST");
		assertTrue(current().isNull());
	}

	@Test
	void deferralsMustBeDistinctPendingKeysInThisPlan() throws Exception {
		setupPlanInputs();
		for (Object bad : List.of("http-rest", List.of("unknown"), List.of("http-rest", "http-rest"),
				List.of(123), List.of(""), List.of("git-review"))) {
			error(student.post(PREVIEW, Map.of("deferred", bad), 400), "INVALID_DEFERRAL");
		}
		create();
		student.put(COMPLETE, Map.of(), 200);
		error(student.post(PREVIEW, Map.of("deferred", List.of("http-rest")), 400), "INVALID_DEFERRAL");
	}

	@Test
	void rejectsClientOwnershipSlotsAndCompletionMetadata() throws Exception {
		setupPlanInputs();
		error(student.get(PLAN + "?studentId=1", 400), "INVALID_REQUEST");
		error(student.post(PREVIEW, Map.of("studentId", 1), 400), "INVALID_REQUEST");
		error(student.put(PLAN, Map.of("previewId", 1), 400), "INVALID_REQUEST");
		error(student.put(PLAN, Map.of("previewId", "bad"), 400), "INVALID_REQUEST");
		var draft = preview(Map.of());
		var forged = Map.of("previewId", draft.get("previewId").asString(), "days", List.of());
		error(student.put(PLAN, forged, 400), "INVALID_REQUEST");
		assertTrue(current().isNull());
		student.put(PLAN, confirm(draft), 201);
		error(student.put(COMPLETE, Map.of("minutesUsed", 999), 400), "INVALID_REQUEST");
		error(student.put(COMPLETE + "?studentId=1", Map.of(), 400), "INVALID_REQUEST");
		error(student.put(PLAN + "/tasks/git-review/completion", Map.of(), 404), "TASK_NOT_FOUND");
		assertEquals(0, current().get("progressRev").asInt());
	}

	@Test
	void anAlreadyRecordedCompletionCanBeRetriedAfterTheExerciseLeavesThePlan() throws Exception {
		setupPlanInputs();
		create();
		var receipt = student.put(COMPLETE, Map.of(), 200);
		student.put(PROFILE, Map.of("education", "", "skills", List.of("React.js", "GraphQL"), "profileRev", 0), 200);
		student.put(PLAN, confirm(preview(Map.of())), 200);
		var empty = current();
		assertTrue(empty.get("gapsWithoutExercises").isEmpty());
		assertEquals(0, empty.get("progress").get("totalCount").asInt());
		assertEquals(60, empty.get("minutesUsedToday").asInt());
		assertTrue(empty.get("completed").isEmpty());
		var credits = empty.get("activity").get("days").get(6).get("exercises");
		assertEquals(1, credits.size());
		assertEquals(2, credits.get(0).size());
		assertEquals("Review HTTP and REST", credits.get(0).get("title").asString());
		assertEquals(60, credits.get(0).get("minutes").asInt());
		assertEquals(receipt, student.put(COMPLETE, Map.of(), 200));
		assertEquals(empty, current());
	}

	@Test
	void aDifferentConfirmedJobRequiresANewPreviewEvenIfTheSavedPlanStillLoads() throws Exception {
		setupPlanInputs();
		create();
		var old = confirm(preview(Map.of()));
		student.put(JOB, job(1, "PREFERRED"), 200);
		error(student.put(PLAN, old, 409), "PLAN_CONFLICT");
		assertEquals("JOB_CHANGED", current().get("reviewReasons").get(0).asString());
		error(student.post(PREVIEW, Map.of(), 409), "JOB_REVIEW_REQUIRED");
		assertEquals(1, current().get("planRev").asInt());
	}

	@Test
	void finishingAnExerciseEarlyCanLeaveLessTimeThanTheApprovedSlotsNeed() throws Exception {
		setupPlanInputs();
		create();
		student.put(PLAN + "/tasks/react-skills/completion", Map.of(), 200);
		var saved = current();
		assertEquals("OVER_BUDGET", saved.get("reviewReasons").get(0).asString());
		assertEquals(120, saved.get("days").get(0).get("scheduledMinutes").asInt());
		assertEquals(60, preview(Map.of()).get("plan").get("days").get(0).get("scheduledMinutes").asInt());
		assertEquals(saved, current());
	}

	@Test
	void completingAHeldPrerequisiteFlagsThePlanWithoutSilentlyMovingItsDependants() throws Exception {
		setupPlanInputs();
		var held = preview(Map.of("deferred", List.of("http-rest")));
		student.put(PLAN, confirm(held), 201);
		student.put(COMPLETE, Map.of(), 200);
		var saved = current();
		assertEquals("PREREQUISITE_COMPLETED", saved.get("reviewReasons").get(0).asString());
		assertEquals(4, saved.get("unscheduled").size());
		assertTrue(preview(Map.of()).get("plan").get("unscheduled").isEmpty());
	}

	@Test
	void unexpectedPreviewFailuresHavePrivateDiagnosticsAndLeaveMyApprovedPlanIntact() throws Exception {
		setupPlanInputs();
		create();
		student.put(COMPLETE, Map.of(), 200);
		var saved = current();
		var request = Map.of("goal", goal(180, 1));
		var logger = (Logger) LoggerFactory.getLogger(StudyPlanController.class);
		var log = new ListAppender<ILoggingEvent>();
		log.start();
		logger.addAppender(log);
		try {
			var problem = new IllegalStateException(email, new IllegalArgumentException(PHRASE));
			when(release.catalogue()).thenThrow(problem, problem).thenReturn(ExerciseReleases.current());
			String previous = null;
			for (int attempt = 0; attempt < 2; attempt++) {
				var response = student.post(PREVIEW, request, 500);
				error(response, "PREVIEW_FAILED");
				assertEquals(2, response.size());
				String reference = response.get("reference").asString();
				assertTrue(reference.matches("PRV-[0-9a-f]{12}"));
				assertNotEquals(previous, reference);
				previous = reference;
				var event = log.list.stream().filter(e -> e.getFormattedMessage().contains(reference))
						.findFirst().orElseThrow();
				assertNull(event.getThrowableProxy());
				String message = event.getFormattedMessage();
				assertTrue(message.contains("IllegalStateException") && message.contains("IllegalArgumentException"));
				assertFalse(message.contains(email) || message.contains(PHRASE));
			}
		} finally {
			logger.detachAppender(log);
			log.stop();
		}
		assertEquals(saved, current());
		assertTrue(preview(request).has("previewId"));
		assertEquals(saved, current());
	}

	@Test
	void aCycleRejectsPreviewAndApprovalWithoutChangingTheGoalOrRecordedWork() throws Exception {
		setupPlanInputs();
		create();
		student.put(COMPLETE, Map.of(), 200);
		var before = current();
		var originalGoal = student.get(GOAL, 200);
		var pending = confirm(preview(Map.of("goal", goal(180, 1))));
		breakCatalogue();

		for (var response : List.of(student.post(PREVIEW, Map.of(), 503), student.put(PLAN, pending, 503))) {
			error(response, "CATALOGUE_UNAVAILABLE");
			assertEquals(2, response.size());
			assertEquals(3, response.get("blockedExercises").size());
			assertEquals("Read a list", response.get("blockedExercises").get(0).asString());
			assertEquals("Sort a list", response.get("blockedExercises").get(1).asString());
			assertEquals("Display a list", response.get("blockedExercises").get(2).asString());
		}
		assertEquals(before, current());
		assertEquals(originalGoal, student.get(GOAL, 200));
	}

	@Test
	void aBrokenUpdateStillAllowsReadingAndCompletingTheLastApprovedRelease() throws Exception {
		setupPlanInputs();
		create();
		when(release.revision()).thenReturn("broken-update");
		breakCatalogue();
		error(student.post(PREVIEW, Map.of(), 503), "CATALOGUE_UNAVAILABLE");
		var saved = current();
		assertEquals("CATALOGUE_CHANGED", saved.get("reviewReasons").get(0).asString());
		assertEquals("exercises-1", saved.get("sources").get("catalogueRev").asString());
		student.put(COMPLETE, Map.of(), 200);
		student.put(COMPLETE, Map.of(), 200);
		assertEquals(1, current().get("progressRev").asInt());
		assertEquals(60, current().get("minutesUsedToday").asInt());
	}

	@Test
	void aBrokenFirstPreviewNeverCreatesAPlanOrChangesTheSavedGoal() throws Exception {
		setupPlanInputs();
		var before = student.get(GOAL, 200);
		breakCatalogue();
		var failure = student.post(PREVIEW, Map.of("goal", goal(180, 1)), 503);
		error(failure, "CATALOGUE_UNAVAILABLE");
		assertFalse(failure.has("previewId"));
		assertTrue(current().isNull());
		assertEquals(before, student.get(GOAL, 200));
	}

	@Test
	void aMissingArchiveCannotBeMistakenForAnEmptyPlanOrReplaced() throws Exception {
		setupPlanInputs();
		var saved = create();
		var pending = confirm(preview(Map.of("goal", goal(180, 1))));
		String sql = "UPDATE study_plans SET catalogue_rev = ? WHERE student_id = ?";
		jdbc.update(sql, "missing-archive", studentId);
		try {
			var response = student.get(PLAN, 503);
			error(response, "CATALOGUE_UNAVAILABLE");
			assertTrue(response.get("blockedExercises").isEmpty());
			assertEquals(2, response.size());
			error(student.post(PREVIEW, Map.of(), 503), "CATALOGUE_UNAVAILABLE");
			error(student.put(PLAN, pending, 503), "CATALOGUE_UNAVAILABLE");
			error(student.put(COMPLETE, Map.of(), 503), "CATALOGUE_UNAVAILABLE");
		} finally {
			jdbc.update(sql, "exercises-1", studentId);
		}
		assertEquals(saved, current());
	}

	private void breakCatalogue() {
		var invalid = new ExerciseRelease("broken-update", () -> List.of(
				new Exercise("a", "Java", "Read a list", 30, "Reason", "Check", List.of("b")),
				new Exercise("b", "Java", "Sort a list", 30, "Reason", "Check", List.of("a")),
				new Exercise("c", "Java", "Display a list", 30, "Reason", "Check", List.of("a")),
				new Exercise("d", "Java", "Unrelated", 30, "Reason", "Check", List.of())));
		when(release.catalogue()).thenAnswer(call -> invalid.catalogue());
	}

	private static void error(JsonNode response, String code) {
		assertEquals(code, response.get("code").asString());
	}

	private static Map<String, Object> goal(int minutes, Object revision) {
		return Map.of("targetRole", "Developer", "deadline", "2026-12-25",
				"dailyMinutes", minutes, "timeZone", "Asia/Kolkata", "goalRev", revision);
	}

	private static Map<String, Object> job(int revision, String category) {
		return Map.of("jobRev", revision, "description", "Developer", "skills", List.of(
				Map.of("name", "React.js", "importance", category),
				Map.of("name", "GraphQL", "importance", category)));
	}

	private void setupPlanInputs() throws Exception {
		student.put(GOAL, goal(120, 0), 201);
		student.put(JOB, job(0, "REQUIRED"), 201);
	}

	private JsonNode current() throws Exception {
		return student.get(PLAN, 200).get("plan");
	}

	private JsonNode preview(Map<String, ?> body) throws Exception {
		return student.post(PREVIEW, body, 200);
	}

	private static Map<String, String> confirm(JsonNode preview) {
		return Map.of("previewId", preview.get("previewId").asString());
	}

	private JsonNode create() throws Exception {
		return student.put(PLAN, confirm(preview(Map.of())), 201).get("plan");
	}

	private final class Browser {
		private String cookie;
		private String token;

		void login(String address) throws Exception {
			refresh();
			post("/api/session", Map.of("email", address, "password", PHRASE), 200);
			refresh();
		}

		void refresh() throws Exception {
			token = get("/api/csrf", 200).get("token").asString();
		}

		JsonNode get(String path, int expected) throws Exception {
			return send("GET", path, null, expected);
		}

		JsonNode post(String path, Object body, int expected) throws Exception {
			return send("POST", path, json.writeValueAsString(body), expected);
		}

		JsonNode put(String path, Object body, int expected) throws Exception {
			return send("PUT", path, json.writeValueAsString(body), expected);
		}

		JsonNode send(String method, String path, String data, int expected) throws Exception {
			var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
					.timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
			if (cookie != null) {
				builder.header("Cookie", cookie);
			}
			if (token != null && !"GET".equals(method)) {
				builder.header("X-CSRF-TOKEN", token);
			}
			if (data != null) {
				builder.header("Content-Type", "application/json");
			}
			var request = builder.method(method, data == null ? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(data)).build();
			var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
			for (String value : response.headers().allValues("Set-Cookie")) {
				if (value.startsWith("JSESSIONID=")) {
					cookie = value.contains("Max-Age=0") ? null : value.split(";", 2)[0];
				}
			}
			assertEquals(expected, response.statusCode(), method + " " + path);
			assertEquals("no-store", response.headers().firstValue("Cache-Control").orElse(""));
			return expected == 204 ? null : json.readTree(response.body());
		}
	}
}
