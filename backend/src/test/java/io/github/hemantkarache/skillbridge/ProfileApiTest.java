package io.github.hemantkarache.skillbridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import io.github.hemantkarache.skillbridge.identity.StudentRegistrationService;
import io.github.hemantkarache.skillbridge.profile.ProfileService;
import io.github.hemantkarache.skillbridge.profile.ProfileUpdate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
class ProfileApiTest {

	private static final String PATH = "/api/me/profile";
	private static final String SAMPLE = "Fictional student phrase";
	private static final String EMPTY = """
			{"education":null,"skills":[],"profileRev":0,"skillRev":0}
			""";
	private static final String FIRST = """
			{"education":"  BE  ","skills":[" React.js ","Java","React","JAVA"],"profileRev":0}
			""";
	private static final String SAVED = """
			{"education":"BE","skills":["Java","React.js"],"profileRev":1,"skillRev":1}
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
			jdbc.update("DELETE FROM profile_skills WHERE student_id = ?", id);
			jdbc.update("DELETE FROM profiles WHERE student_id = ?", id);
			jdbc.update("DELETE FROM accounts WHERE student_id = ?", id);
		}
	}

	@Test
	void mergesAliasesAndRestoresTheCommittedProfileAfterSigningInAgain() throws Exception {
		expectProfile(student, EMPTY);
		save(student, FIRST).andExpect(status().isOk()).andExpect(content().json(SAVED, JsonCompareMode.STRICT));
		mvc.perform(delete("/api/session").session(student).header("X-CSRF-TOKEN", token(student)))
				.andExpect(status().isNoContent());
		expectProfile(login(email), SAVED);
		assertThat(jdbc.queryForList("SELECT skill_key FROM profile_skills WHERE student_id = ? ORDER BY skill_key",
				String.class, studentId)).containsExactly("java", "react");
	}

	@Test
	void reorderIsANoOpAndEducationOrSpellingOnlyChangesTheProfileRevision() throws Exception {
		save(student, FIRST).andExpect(status().isOk());
		save(student, """
				{"education":"BE","skills":["Java","React.js","React"],"profileRev":1}
				""").andExpect(status().isOk()).andExpect(content().json(SAVED, JsonCompareMode.STRICT));
		save(student, """
				{"education":"BTech","skills":["Java","React.js"],"profileRev":1}
				""").andExpect(status().isOk()).andExpect(content().json("""
				{"education":"BTech","skills":["Java","React.js"],"profileRev":2,"skillRev":1}
				""", JsonCompareMode.STRICT));
		save(student, """
				{"education":"BTech","skills":["JAVA","React"],"profileRev":2}
				""").andExpect(status().isOk());
		expectProfile(student, """
				{"education":"BTech","skills":["JAVA","React"],"profileRev":3,"skillRev":1}
				""");
	}

	@Test
	void replacingKeysAndClearingSkillsAdvanceEachRevisionOncePerSave() throws Exception {
		save(student, FIRST).andExpect(status().isOk());
		save(student, """
				{"education":"BE","skills":["JS","Git","Java"],"profileRev":1}
				""").andExpect(status().isOk());
		expectProfile(student, """
				{"education":"BE","skills":["Git","Java","JS"],"profileRev":2,"skillRev":2}
				""");
		save(student, """
				{"education":null,"skills":[],"profileRev":2}
				""").andExpect(status().isOk());
		expectProfile(student, """
				{"education":null,"skills":[],"profileRev":3,"skillRev":3}
				""");
	}

	@Test
	void rejectsInvalidAndStaleRequestsWithoutLosingSavedValues() throws Exception {
		save(student, FIRST).andExpect(status().isOk());
		save(student, """
				{"education":"Changed","skills":["SQL"," "],"profileRev":1}
				""").andExpect(status().isBadRequest());
		save(student, """
				{"education":"Changed","skills":[],"profileRev":0}
				""").andExpect(status().isConflict())
				.andExpect(content().json("{\"code\":\"PROFILE_CONFLICT\"}", JsonCompareMode.STRICT));
		save(student, FIRST).andExpect(status().isConflict());
		expectProfile(student, SAVED);
	}

	@Test
	void studentsCannotReadOrReplaceOneAnothersProfiles() throws Exception {
		String otherEmail = UUID.randomUUID() + "@example.test";
		register(otherEmail);
		MockHttpSession other = login(otherEmail);
		save(student, FIRST).andExpect(status().isOk());
		expectProfile(other, EMPTY);
		mvc.perform(get(PATH).session(other).queryParam("studentId", Long.toString(studentId)))
				.andExpect(status().isBadRequest());
		save(other, """
				{"studentId":%d,"education":null,"skills":[],"profileRev":1}
				""".formatted(studentId)).andExpect(status().isBadRequest());
		save(other, """
				{"education":"MS","skills":["JAVA"],"profileRev":0}
				""").andExpect(status().isOk());
		expectProfile(student, SAVED);
		expectProfile(other, """
				{"education":"MS","skills":["JAVA"],"profileRev":1,"skillRev":1}
				""");
	}

	@Test
	void aMissingProfileIsNeverRecreatedByAnEdit() throws Exception {
		jdbc.update("DELETE FROM profiles WHERE student_id = ?", studentId);
		String missing = "{\"code\":\"PROFILE_NOT_FOUND\"}";
		mvc.perform(get(PATH).session(student)).andExpect(status().isNotFound())
				.andExpect(content().json(missing, JsonCompareMode.STRICT));
		save(student, FIRST).andExpect(status().isNotFound())
				.andExpect(content().json(missing, JsonCompareMode.STRICT));
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM profiles WHERE student_id = ?",
				Integer.class, studentId)).isZero();
	}

	@Test
	void rollingBackAfterAFlushRestoresTheSummarySkillsAndRevisions(@Autowired ProfileService profiles,
			@Autowired PlatformTransactionManager transactions) throws Exception {
		save(student, FIRST).andExpect(status().isOk());
		new TransactionTemplate(transactions).executeWithoutResult(tx -> {
			profiles.update(studentId, new ProfileUpdate(Map.of(
					"profileRev", 1, "education", "Changed", "skills", List.of("Git"))));
			assertThat(jdbc.queryForList("SELECT skill_key FROM profile_skills WHERE student_id = ?",
					String.class, studentId)).containsExactly("git");
			tx.setRollbackOnly();
		});
		expectProfile(student, SAVED);
	}

	@Test
	void concurrentSessionsSavingOneRevisionProduceExactlyOneWinner() throws Exception {
		MockHttpSession second = login(email);
		CyclicBarrier start = new CyclicBarrier(2);
		try (var pool = Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> compete(student, "Java", start));
			var other = pool.submit(() -> compete(second, "SQL", start));
			int firstStatus = first.get(20, TimeUnit.SECONDS);
			int otherStatus = other.get(20, TimeUnit.SECONDS);
			assertThat(List.of(firstStatus, otherStatus)).containsExactlyInAnyOrder(200, 409);
			String winner = firstStatus == 200 ? "Java" : "SQL";
			expectProfile(student, """
					{"education":"%s","skills":["%s"],"profileRev":1,"skillRev":1}
					""".formatted(winner, winner));
		}
	}

	private int compete(MockHttpSession session, String name, CyclicBarrier start) throws Exception {
		var request = put(PATH).session(session).header("X-CSRF-TOKEN", token(session))
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"education":"%s","skills":["%s"],"profileRev":0}
						""".formatted(name, name));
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

	private ResultActions save(MockHttpSession session, String body) throws Exception {
		return mvc.perform(put(PATH).session(session).header("X-CSRF-TOKEN", token(session))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private void expectProfile(MockHttpSession session, String expected) throws Exception {
		mvc.perform(get(PATH).session(session)).andExpect(status().isOk())
				.andExpect(content().json(expected, JsonCompareMode.STRICT));
	}
}
