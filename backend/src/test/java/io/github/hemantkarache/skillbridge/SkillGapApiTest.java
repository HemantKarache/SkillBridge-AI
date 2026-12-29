package io.github.hemantkarache.skillbridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
class SkillGapApiTest {

	private static final String PATH = "/api/me/skill-gap";
	private static final String SAMPLE = "Fictional student phrase";
	private static final String EMPTY = """
			{"matchedRequired":[],"missingRequired":[],"preferred":[],
			 "matchedCount":0,"requiredCount":0,"coveragePercent":null}
			""";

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
			jdbc.update("DELETE FROM profile_skills WHERE student_id = ?", id);
			jdbc.update("DELETE FROM profiles WHERE student_id = ?", id);
			jdbc.update("DELETE FROM accounts WHERE student_id = ?", id);
		}
	}

	@Test
	void requiresAnAuthenticatedSession() throws Exception {
		mvc.perform(get(PATH)).andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("""
						{"code":"AUTHENTICATION_REQUIRED"}
						""", JsonCompareMode.STRICT));
	}

	@Test
	void rejectsAnOwnerInTheQueryAndRejectsWrites() throws Exception {
		mvc.perform(get(PATH + "?studentId=123").session(student)).andExpect(status().isBadRequest())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("""
						{"code":"INVALID_REQUEST"}
						""", JsonCompareMode.STRICT));
		mvc.perform(put(PATH).session(student).header("X-CSRF-TOKEN", token(student)))
				.andExpect(status().isNotFound());
	}

	@Test
	void doesNotCreateAJobWhenReadingAnEmptyComparison() throws Exception {
		saveProfile(0, "React");
		expectComparison(student, EMPTY);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM target_jobs WHERE student_id = ?",
				Integer.class, studentId)).isZero();
	}

	@Test
	void reportsOnlyPreferredNamesWithoutAPercentage() throws Exception {
		confirm(0, List.of(), List.of("Git", "Docker"));
		expectComparison(student, """
				{"matchedRequired":[],"missingRequired":[],"preferred":["Docker","Git"],
				 "matchedCount":0,"requiredCount":0,"coveragePercent":null}
				""");
	}

	@Test
	void readsOnlyConfirmedSkillsAndNeverReturnsPersonalFieldsOrThePosting() throws Exception {
		saveProfile(0, "JavaScript", "React.js", "Docker");
		confirm(0, List.of("React", "Java", "GraphQL"), List.of("Docker"));
		expectComparison(student, """
				{"matchedRequired":["React"],"missingRequired":["GraphQL","Java"],"preferred":["Docker"],
				 "matchedCount":1,"requiredCount":3,"coveragePercent":33}
				""");
	}

	@Test
	void observesProfileAndJobChangesFromAnotherSessionWithoutChangingRevisions() throws Exception {
		var second = login(email);
		confirm(0, List.of("React"), List.of("Git"));
		expectComparison(second, """
				{"matchedRequired":[],"missingRequired":["React"],"preferred":["Git"],
				 "matchedCount":0,"requiredCount":1,"coveragePercent":0}
				""");
		saveProfile(0, "React.js");
		expectComparison(second, """
				{"matchedRequired":["React"],"missingRequired":[],"preferred":["Git"],
				 "matchedCount":1,"requiredCount":1,"coveragePercent":100}
				""");
		confirm(1, List.of("React", "SQL"), List.of());
		String updated = """
				{"matchedRequired":["React"],"missingRequired":["SQL"],"preferred":[],
				 "matchedCount":1,"requiredCount":2,"coveragePercent":50}
				""";
		expectComparison(second, updated);
		expectComparison(student, updated);
		assertThat(jdbc.queryForObject("SELECT job_rev FROM target_jobs WHERE student_id = ?",
				Long.class, studentId)).isEqualTo(2L);
		assertThat(jdbc.queryForObject("SELECT profile_rev FROM profiles WHERE student_id = ?",
				Long.class, studentId)).isEqualTo(1L);
	}

	@Test
	void keepsBothSidesOfTheComparisonScopedToOneStudent() throws Exception {
		saveProfile(0, "React");
		confirm(0, List.of("Node.js"), List.of("Docker"));
		String otherEmail = UUID.randomUUID() + "@example.test";
		register(otherEmail);
		var other = login(otherEmail);
		expectComparison(other, EMPTY);
		save(other, "/api/me/job", Map.of("description", "Another posting", "jobRev", 0,
				"skills", List.of(Map.of("name", "React", "importance", "REQUIRED"))), 201);
		expectComparison(other, """
				{"matchedRequired":[],"missingRequired":["React"],"preferred":[],
				 "matchedCount":0,"requiredCount":1,"coveragePercent":0}
				""");
		expectComparison(student, """
				{"matchedRequired":[],"missingRequired":["Node.js"],"preferred":["Docker"],
				 "matchedCount":0,"requiredCount":1,"coveragePercent":0}
				""");
	}

	private void saveProfile(int revision, String... names) throws Exception {
		save(student, "/api/me/profile", Map.of("education", "Test", "profileRev", revision,
				"skills", List.of(names)), 200);
	}

	private void confirm(int revision, List<String> required, List<String> preferred) throws Exception {
		var skills = new ArrayList<Map<String, String>>();
		required.forEach(name -> skills.add(Map.of("name", name, "importance", "REQUIRED")));
		preferred.forEach(name -> skills.add(Map.of("name", name, "importance", "PREFERRED")));
		save(student, "/api/me/job", Map.of("description", "Python and SQL", "jobRev", revision,
				"skills", skills), revision == 0 ? 201 : 200);
	}

	private void save(MockHttpSession session, String path, Map<String, Object> payload, int expected) throws Exception {
		mvc.perform(put(path).session(session).header("X-CSRF-TOKEN", token(session))
				.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(payload)))
				.andExpect(status().is(expected));
	}

	private void expectComparison(MockHttpSession session, String expected) throws Exception {
		mvc.perform(get(PATH).session(session)).andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json(expected, JsonCompareMode.STRICT));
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
}
