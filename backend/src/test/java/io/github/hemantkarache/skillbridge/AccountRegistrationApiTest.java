package io.github.hemantkarache.skillbridge;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
class AccountRegistrationApiTest {

	private static final String SAMPLE = "  Fictional \"student\" phrase 🌱  ";

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encoder;

	@Autowired
	private JsonMapper json;

	private MockMvc mvc;
	private String email;

	@BeforeEach
	void prepare(@Autowired WebApplicationContext context) {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("skillbridge_test");
		// Reuse the same Spring context and MySQL container as the repository tests.
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		email = UUID.randomUUID() + "@example.test";
	}

	@AfterEach
	void removeTestStudent() {
		if (email != null) {
			jdbc.update("DELETE FROM profiles WHERE student_id IN (SELECT student_id FROM accounts WHERE email_key = ?)",
					email);
			jdbc.update("DELETE FROM accounts WHERE email_key = ?", email);
		}
	}

	@Test
	void returnsTheIdSharedByTheCommittedAccountAndProfile() throws Exception {
		ResultActions response = register(" " + email.toUpperCase(Locale.ROOT) + " ", SAMPLE)
				.andExpect(status().isCreated())
				.andExpect(unauthenticated());

		Long id = jdbc.queryForObject("""
				SELECT a.student_id FROM accounts a JOIN profiles p ON p.student_id = a.student_id
				WHERE a.email_key = ? AND p.education IS NULL AND p.profile_rev = 0 AND p.skill_rev = 0
				""", Long.class, email);
		assertThat(id).isPositive();
		response.andExpect(content().json("{\"studentId\":" + id + "}", JsonCompareMode.STRICT));

		String hash = storedHash();
		assertTrue(encoder.matches(SAMPLE, hash));
		assertFalse(encoder.matches(SAMPLE.strip(), hash));
	}

	@Test
	void duplicateRequestPreservesTheOriginalAccount() throws Exception {
		register(email, SAMPLE).andExpect(status().isCreated());
		String before = storedHash();

		register(" " + email.toUpperCase(Locale.ROOT) + " ", "Another fictional phrase")
				.andExpect(status().isConflict())
				.andExpect(content().json("{\"code\":\"REGISTRATION_CONFLICT\"}", JsonCompareMode.STRICT));

		assertTrue(before.equals(storedHash()), "Stored credentials changed");
		assertThat(jdbc.queryForObject("""
				SELECT COUNT(*) FROM accounts a JOIN profiles p ON p.student_id = a.student_id
				WHERE a.email_key = ?
				""", Integer.class, email)).isOne();
	}

	@Test
	void malformedEmailGetsAnEmailError() throws Exception {
		email = email.replace("@", "-");
		register(email, SAMPLE)
				.andExpect(status().isBadRequest())
				.andExpect(content().json("{\"code\":\"INVALID_EMAIL\"}", JsonCompareMode.STRICT));
		assertNoAccount();
	}

	@Test
	void shortPasswordCannotCreateAnAccount() throws Exception {
		register(email, "too short")
				.andExpect(status().isBadRequest())
				.andExpect(content().json("{\"code\":\"INVALID_PASSWORD\"}", JsonCompareMode.STRICT));
		assertNoAccount();
	}

	@Test
	void missingCsrfTokenLeavesTheDatabaseUnchanged() throws Exception {
		mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsBytes(Map.of("email", email, "password", SAMPLE))))
				.andExpect(status().isForbidden())
				.andExpect(content().json("{\"code\":\"INVALID_CSRF_TOKEN\"}", JsonCompareMode.STRICT));
		assertNoAccount();
	}

	@Test
	void aTokenFromAnotherSessionCannotCreateAnAccount() throws Exception {
		MockHttpSession first = new MockHttpSession();
		MockHttpSession second = new MockHttpSession();
		String otherToken = csrfToken(first);
		csrfToken(second);

		mvc.perform(post("/api/accounts").session(second).header("X-CSRF-TOKEN", otherToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsBytes(Map.of("email", email, "password", SAMPLE))))
				.andExpect(status().isForbidden())
				.andExpect(content().json("{\"code\":\"INVALID_CSRF_TOKEN\"}", JsonCompareMode.STRICT));
		assertNoAccount();
	}

	private void assertNoAccount() {
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM accounts WHERE email_key = ?",
				Integer.class, email)).isZero();
	}

	private ResultActions register(String address, String password) throws Exception {
		byte[] body = json.writeValueAsBytes(Map.of("email", address, "password", password));
		MockHttpSession session = new MockHttpSession();
		String token = csrfToken(session);
		return mvc.perform(post("/api/accounts").session(session).header("X-CSRF-TOKEN", token)
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private String csrfToken(MockHttpSession session) throws Exception {
		byte[] body = mvc.perform(get("/api/csrf").session(session))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();
		return json.readTree(body).get("token").asString();
	}

	private String storedHash() {
		return jdbc.queryForObject("SELECT password_hash FROM accounts WHERE email_key = ?", String.class, email);
	}
}
