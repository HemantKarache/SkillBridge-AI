package io.github.hemantkarache.skillbridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import io.github.hemantkarache.skillbridge.identity.StudentRegistrationService;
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
class JobApiTest {

	private static final String PATH = "/api/me/job";
	private static final String SAMPLE = "Fictional student phrase";
	private static final String EMPTY = """
			{"description":null,"skills":[],"jobRev":0}
			""";
	private static final String CONFLICT = "{\"code\":\"JOB_CONFLICT\"}";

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
			jdbc.update("DELETE FROM job_skills WHERE student_id = ?", id);
			jdbc.update("DELETE FROM target_jobs WHERE student_id = ?", id);
			jdbc.update("DELETE FROM profiles WHERE student_id = ?", id);
			jdbc.update("DELETE FROM accounts WHERE student_id = ?", id);
		}
	}

	@Test
	void readingAnUnsetJobDoesNotCreateRowsAndAnUnknownRevisionCannotCreateOne() throws Exception {
		expectJob(student, EMPTY);
		save(student, job("Designer", 2)).andExpect(status().isConflict())
				.andExpect(content().json(CONFLICT, JsonCompareMode.STRICT));
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM target_jobs WHERE student_id = ?",
				Integer.class, studentId)).isZero();
	}

	@Test
	void restoresOnlyReviewedRequirementsAfterSignInAndPreservesTheProfile() throws Exception {
		String request = """
				{"description":"React.js and SQL","jobRev":0,"skills":[
				 {"name":"GraphQL","importance":"PREFERRED"},
				 {"name":" React ","importance":"REQUIRED"},
				 {"name":"ReactJS","importance":"REQUIRED"}]}
				""";
		String expected = """
				{"description":"React.js and SQL","jobRev":1,"skills":[
				 {"name":"React","importance":"REQUIRED","start":0,"end":8},
				 {"name":"GraphQL","importance":"PREFERRED","start":null,"end":null}]}
				""";
		save(student, request).andExpect(status().isCreated())
				.andExpect(content().json(expected, JsonCompareMode.STRICT));
		mvc.perform(delete("/api/session").session(student).header("X-CSRF-TOKEN", token(student)))
				.andExpect(status().isNoContent());
		MockHttpSession restored = login(email);
		expectJob(restored, expected);
		mvc.perform(get("/api/me/profile").session(restored)).andExpect(status().isOk())
				.andExpect(content().json("""
						{"education":null,"skills":[],"profileRev":0,"skillRev":0}
						""", JsonCompareMode.STRICT));
	}

	@Test
	void identicalConfirmationKeepsTheRevisionAndStaleConfirmationsNeverReplaceNewerOnes() throws Exception {
		save(student, job("Designer", 0)).andExpect(status().isCreated());
		save(student, job("Designer", 1)).andExpect(status().isOk())
				.andExpect(content().json(view("Designer", 1), JsonCompareMode.STRICT));
		save(student, job("Analyst", 1)).andExpect(status().isOk())
				.andExpect(content().json(view("Analyst", 2), JsonCompareMode.STRICT));
		save(student, job("Old version", 1)).andExpect(status().isConflict())
				.andExpect(content().json(CONFLICT, JsonCompareMode.STRICT));
		expectJob(student, view("Analyst", 2));
	}

	@Test
	void replacingRequirementsRemovesOldSkillsAndUpdatesTheCategory() throws Exception {
		save(student, """
				{"description":"Java and SQL","jobRev":0,"skills":[
				 {"name":"Java","importance":"PREFERRED"},{"name":"SQL","importance":"REQUIRED"}]}
				""").andExpect(status().isCreated());
		save(student, """
				{"description":"Java and SQL","jobRev":1,"skills":[{"name":"Java","importance":"REQUIRED"}]}
				""").andExpect(status().isOk());
		expectJob(student, """
				{"description":"Java and SQL","jobRev":2,"skills":[
				 {"name":"Java","importance":"REQUIRED","start":0,"end":4}]}
				""");
	}

	@Test
	void rejectsInvalidJobsWithNoPartialChanges() throws Exception {
		save(student, job("Analyst", 0)).andExpect(status().isCreated());
		save(student, job("Designer", 1).replace("PREFERRED", "MAYBE"))
				.andExpect(status().isBadRequest())
				.andExpect(content().json("{\"code\":\"INVALID_REQUIREMENTS\"}", JsonCompareMode.STRICT));
		save(student, """
				{"description":"React","skills":[{"name":"React","importance":"REQUIRED"},
				 {"name":"React.js","importance":"PREFERRED"}],"jobRev":1}
				""").andExpect(status().isBadRequest())
				.andExpect(content().json("{\"code\":\"CONFLICTING_IMPORTANCE\"}", JsonCompareMode.STRICT));
		save(student, "{").andExpect(status().isBadRequest());
		expectJob(student, view("Analyst", 1));
	}

	@Test
	void sessionsCannotReadOrReplaceAnotherStudentsPosting() throws Exception {
		String otherEmail = UUID.randomUUID() + "@example.test";
		register(otherEmail);
		MockHttpSession other = login(otherEmail);
		save(student, job("Analyst", 0)).andExpect(status().isCreated());
		expectJob(other, EMPTY);
		mvc.perform(get(PATH + "?studentId=" + studentId).session(other)).andExpect(status().isBadRequest());
		save(other, job("Designer", 1).replace("\"jobRev\"", "\"studentId\":" + studentId + ",\"jobRev\""))
				.andExpect(status().isBadRequest());
		save(other, job("Designer", 0)).andExpect(status().isCreated());
		expectJob(other, view("Designer", 1));
		expectJob(student, view("Analyst", 1));
	}

	@Test
	void requiresAuthenticationAndCsrfForWrites() throws Exception {
		mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
		mvc.perform(put(PATH).session(student).contentType(MediaType.APPLICATION_JSON).content(job("Analyst", 0)))
				.andExpect(status().isForbidden());
		expectJob(student, EMPTY);
	}

	@Test
	void simultaneousFirstConfirmationsHaveOneWinner() throws Exception {
		expectSingleWinner(0, 201);
	}

	@Test
	void simultaneousReplacementsHaveOneWinner() throws Exception {
		save(student, job("Developer", 0)).andExpect(status().isCreated());
		expectSingleWinner(1, 200);
	}

	private void expectSingleWinner(int revision, int success) throws Exception {
		MockHttpSession second = login(email);
		CyclicBarrier start = new CyclicBarrier(2);
		try (var pool = Executors.newFixedThreadPool(2)) {
			var left = pool.submit(() -> compete(student, job("Designer", revision), start));
			var right = pool.submit(() -> compete(second, job("Analyst", revision), start));
			int first = left.get(20, TimeUnit.SECONDS);
			int other = right.get(20, TimeUnit.SECONDS);
			assertThat(List.of(first, other)).containsExactlyInAnyOrder(success, 409);
			expectJob(student, view(first == success ? "Designer" : "Analyst", revision + 1));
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

	private static String job(String description, long revision) {
		return """
				{"description":"%s","skills":[{"name":"GraphQL","importance":"PREFERRED"}],"jobRev":%d}
				""".formatted(description, revision);
	}

	private static String view(String description, long revision) {
		return """
				{"description":"%s","skills":[
				 {"name":"GraphQL","importance":"PREFERRED","start":null,"end":null}
				],"jobRev":%d}
				""".formatted(description, revision);
	}

	private ResultActions save(MockHttpSession session, String body) throws Exception {
		return mvc.perform(put(PATH).session(session).header("X-CSRF-TOKEN", token(session))
				.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
	}

	private void expectJob(MockHttpSession session, String expected) throws Exception {
		mvc.perform(get(PATH).session(session)).andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json(expected, JsonCompareMode.STRICT));
	}
}
