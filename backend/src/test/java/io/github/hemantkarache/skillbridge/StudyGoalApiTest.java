package io.github.hemantkarache.skillbridge;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import io.github.hemantkarache.skillbridge.identity.StudentRegistrationService;
import io.github.hemantkarache.skillbridge.planning.StudyGoalRepository;
import io.github.hemantkarache.skillbridge.planning.StudyGoalService;
import io.github.hemantkarache.skillbridge.planning.StudyGoalUpdate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
class StudyGoalApiTest {

	private static final String PATH = "/api/me/goal";
	private static final String SAMPLE = "Fictional student phrase";
	private static final LocalDate DEADLINE = LocalDate.now(ZoneOffset.UTC).plusDays(30);
	private static final String EMPTY = """
			{"targetRole":null,"deadline":null,"dailyMinutes":null,"timeZone":null,"goalRev":0}
			""";
	private static final String CONFLICT = "{\"code\":\"GOAL_CONFLICT\"}";

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private StudentRegistrationService registration;

	private final List<Long> registered = new ArrayList<>();
	private final String email = UUID.randomUUID() + "@example.test";
	private MockMvc mvc;
	private MockHttpSession student;
	private long studentId;

	@BeforeEach
	void prepare(@Autowired WebApplicationContext context) throws Exception {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("skillbridge_test");
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		studentId = register(email);
		student = login(email);
	}

	@AfterEach
	void removeTestStudents() {
		for (long id : registered) {
			jdbc.update("DELETE FROM study_plans WHERE student_id = ?", id);
			jdbc.update("DELETE FROM target_jobs WHERE student_id = ?", id);
			jdbc.update("DELETE FROM study_goals WHERE student_id = ?", id);
			jdbc.update("DELETE FROM profiles WHERE student_id = ?", id);
			jdbc.update("DELETE FROM accounts WHERE student_id = ?", id);
		}
	}

	@Test
	void readingAnUnsetGoalNeverCreatesARowAndAnUnknownRevisionCannotCreateOne() throws Exception {
		expectGoal(student, EMPTY);
		save(student, goal("Developer", 2)).andExpect(status().isConflict())
				.andExpect(content().json(CONFLICT, JsonCompareMode.STRICT));
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM study_goals WHERE student_id = ?",
				Integer.class, studentId)).isZero();
	}

	@Test
	void firstSaveSurvivesLogoutAndSignInWithoutChangingTheProfile() throws Exception {
		save(student, goal("  Java Developer  ", 0)).andExpect(status().isCreated())
				.andExpect(content().json(goal("Java Developer", 1), JsonCompareMode.STRICT));
		mvc.perform(delete("/api/session").session(student).header("X-CSRF-TOKEN", token(student)))
				.andExpect(status().isNoContent());
		MockHttpSession restored = login(email);
		expectGoal(restored, goal("Java Developer", 1));
		mvc.perform(get("/api/me/profile").session(restored)).andExpect(status().isOk())
				.andExpect(content().json("""
						{"education":null,"skills":[],"profileRev":0,"skillRev":0}
						""", JsonCompareMode.STRICT));
	}

	@Test
	void unchangedSaveKeepsItsVersionAndOneEditCanChangeAllSettings() throws Exception {
		save(student, goal("Developer", 0)).andExpect(status().isCreated());
		save(student, goal(" Developer ", 1)).andExpect(status().isOk())
				.andExpect(content().json(goal("Developer", 1), JsonCompareMode.STRICT));
		String changed = """
				{"targetRole":"Analyst","deadline":"%s","dailyMinutes":90,"timeZone":"UTC","goalRev":%d}
				""";
		save(student, changed.formatted(DEADLINE.plusDays(5), 1)).andExpect(status().isOk());
		expectGoal(student, changed.formatted(DEADLINE.plusDays(5), 2));
	}

	@Test
	void reportsAllInvalidFieldsAndPreservesEverySavedValue() throws Exception {
		save(student, goal("Developer", 0)).andExpect(status().isCreated());
		save(student, """
				{"targetRole":"Analyst","deadline":"2000-01-01","dailyMinutes":0,"timeZone":"UTC","goalRev":1}
				""").andExpect(status().isBadRequest()).andExpect(content().json("""
						{"code":"INVALID_GOAL","fields":["deadline","dailyMinutes"]}
						""", JsonCompareMode.STRICT));
		save(student, """
				{"targetRole":" ","deadline":"2027-02-29","dailyMinutes":1.5,"timeZone":"Bad/Zone","goalRev":1}
				""").andExpect(status().isBadRequest()).andExpect(content().json("""
						{"code":"INVALID_GOAL","fields":["targetRole","timeZone","deadline","dailyMinutes"]}
						""", JsonCompareMode.STRICT));
		expectGoal(student, goal("Developer", 1));
	}

	@Test
	void rejectsStaleWritesEvenWhenTheirContentsMatch() throws Exception {
		save(student, goal("Developer", 0)).andExpect(status().isCreated());
		save(student, goal("Developer", 0)).andExpect(status().isConflict())
				.andExpect(content().json(CONFLICT, JsonCompareMode.STRICT));
		save(student, goal("Analyst", 1)).andExpect(status().isOk());
		save(student, goal("Designer", 1)).andExpect(status().isConflict())
				.andExpect(content().json(CONFLICT, JsonCompareMode.STRICT));
		expectGoal(student, goal("Analyst", 2));
	}

	@Test
	void anExpiredGoalCanBeReadAndRenewedUsingItsSavedRevision() throws Exception {
		jdbc.update("""
				INSERT INTO study_goals (student_id, target_role, deadline, daily_minutes, time_zone, goal_rev)
				VALUES (?, 'Developer', '2020-01-01', 120, 'Asia/Kolkata', 7)
				""", studentId);
		String expired = goal("Developer", 7).replace(DEADLINE.toString(), "2020-01-01");
		expectGoal(student, expired);
		save(student, expired).andExpect(status().isBadRequest());
		expectGoal(student, expired);
		save(student, goal("Developer", 7)).andExpect(status().isOk());
		expectGoal(student, goal("Developer", 8));
	}

	@Test
	void twoStudentsCanSetIndependentGoals() throws Exception {
		String secondEmail = UUID.randomUUID() + "@example.test";
		register(secondEmail);
		MockHttpSession other = login(secondEmail);
		save(student, goal("Developer", 0)).andExpect(status().isCreated());
		expectGoal(other, EMPTY);
		mvc.perform(get(PATH).session(other).queryParam("studentId", Long.toString(studentId)))
				.andExpect(status().isBadRequest());
		save(other, goal("Analyst", 1).replace("{", "{\"studentId\":" + studentId + ","))
				.andExpect(status().isBadRequest());
		save(other, goal("Analyst", 0)).andExpect(status().isCreated());
		expectGoal(student, goal("Developer", 1));
		expectGoal(other, goal("Analyst", 1));
	}

	@Test
	void rollingBackAFlushedEditRestoresValuesAndRevision(@Autowired StudyGoalService goals,
			@Autowired StudyGoalRepository rows, @Autowired PlatformTransactionManager transactions) throws Exception {
		save(student, goal("Developer", 0)).andExpect(status().isCreated());
		new TransactionTemplate(transactions).executeWithoutResult(tx -> {
			goals.save(studentId, new StudyGoalUpdate("Analyst", DEADLINE.plusDays(1), 90, "UTC", 1));
			rows.flush();
			assertThat(jdbc.queryForObject("SELECT goal_rev FROM study_goals WHERE student_id = ?",
					Long.class, studentId)).isEqualTo(2L);
			tx.setRollbackOnly();
		});
		expectGoal(student, goal("Developer", 1));
	}

	@Test
	void anApprovedPlanRequiresPreviewBeforeChangingTheStudyBudget() throws Exception {
		save(student, goal("Developer", 0)).andExpect(status().isCreated());
		jdbc.update("INSERT INTO target_jobs VALUES (?, 'Developer', 1, UTC_TIMESTAMP(6))", studentId);
		jdbc.update("INSERT INTO study_plans VALUES (?, 1, 0, 0, 1, 1, 'exercises-1', UTC_TIMESTAMP(6))", studentId);
		String revised = goal("Developer", 1).replace("\"dailyMinutes\":120", "\"dailyMinutes\":90");
		save(student, revised).andExpect(status().isConflict())
				.andExpect(content().json("{\"code\":\"PLAN_PREVIEW_REQUIRED\"}", JsonCompareMode.STRICT));
		expectGoal(student, goal("Developer", 1));
	}

	@Test
	void twoConcurrentFirstSavesCreateExactlyOneGoal() throws Exception {
		expectSingleWinner(0, 201);
	}

	@Test
	void twoConcurrentEditsOfTheSameRevisionHaveOneWinner() throws Exception {
		save(student, goal("Developer", 0)).andExpect(status().isCreated());
		expectSingleWinner(1, 200);
	}

	private void expectSingleWinner(int revision, int success) throws Exception {
		MockHttpSession second = login(email);
		CyclicBarrier start = new CyclicBarrier(2);
		try (var pool = Executors.newFixedThreadPool(2)) {
			var left = pool.submit(() -> compete(student, goal("Designer", revision), start));
			var right = pool.submit(() -> compete(second, goal("Analyst", revision), start));
			int first = left.get(20, TimeUnit.SECONDS);
			int other = right.get(20, TimeUnit.SECONDS);
			assertThat(List.of(first, other)).containsExactlyInAnyOrder(success, 409);
			expectGoal(student, goal(first == success ? "Designer" : "Analyst", revision + 1));
		}
	}

	private int compete(MockHttpSession session, String body, CyclicBarrier start) throws Exception {
		var request = put(PATH).session(session).header("X-CSRF-TOKEN", token(session))
				.contentType(MediaType.APPLICATION_JSON).content(body);
		start.await(10, TimeUnit.SECONDS);
		return mvc.perform(request).andReturn().getResponse().getStatus();
	}

	private long register(String address) {
		long id = registration.register(address, SAMPLE);
		registered.add(id);
		return id;
	}

	private MockHttpSession login(String address) throws Exception {
		MockHttpSession session = new MockHttpSession();
		mvc.perform(post("/api/session").session(session).header("X-CSRF-TOKEN", token(session))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsBytes(Map.of("email", address, "password", SAMPLE))))
				.andExpect(status().isOk());
		return session;
	}

	private String token(MockHttpSession session) throws Exception {
		byte[] body = mvc.perform(get("/api/csrf").session(session)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();
		return json.readTree(body).get("token").asString();
	}

	private static String goal(String role, long revision) {
		return """
				{"targetRole":"%s","deadline":"%s","dailyMinutes":120,"timeZone":"Asia/Kolkata","goalRev":%d}
				""".formatted(role, DEADLINE, revision);
	}

	private ResultActions save(MockHttpSession session, String body) throws Exception {
		return mvc.perform(put(PATH).session(session).header("X-CSRF-TOKEN", token(session))
				.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
	}

	private void expectGoal(MockHttpSession session, String expected) throws Exception {
		mvc.perform(get(PATH).session(session)).andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json(expected, JsonCompareMode.STRICT));
	}
}
