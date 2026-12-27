package io.github.hemantkarache.skillbridge.identity;

import java.time.LocalDate;

import io.github.hemantkarache.skillbridge.planning.StudyGoalController;
import io.github.hemantkarache.skillbridge.planning.StudyGoalService;
import io.github.hemantkarache.skillbridge.planning.StudyGoalUpdate;
import io.github.hemantkarache.skillbridge.planning.StudyGoalView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudyGoalController.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(ApiSecurityConfiguration.class)
class StudyGoalControllerTest {

	private static final String PATH = "/api/me/goal";
	private static final String BODY = """
			{"targetRole":"Developer","deadline":"2030-06-30","dailyMinutes":90,"timeZone":"UTC","goalRev":%d}
			""";

	private final StudentPrincipal student = new StudentPrincipal(42, "student@example.test", "test-only");

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private StudyGoalService goals;

	@Test
	void anonymousReadsRequireSignIn() throws Exception {
		reject(get(PATH), 401, "AUTHENTICATION_REQUIRED");
	}

	@Test
	void csrfDoesNotReplaceAuthentication() throws Exception {
		reject(save(BODY.formatted(0)).with(csrf().asHeader()), 401, "AUTHENTICATION_REQUIRED");
	}

	@Test
	void writesRequireAValidCsrfHeader() throws Exception {
		reject(save(BODY.formatted(0)).with(user(student)), 403, "INVALID_CSRF_TOKEN");
		reject(save(BODY.formatted(0)).with(user(student)).with(csrf()), 403, "INVALID_CSRF_TOKEN");
		reject(save(BODY.formatted(0)).with(user(student)).with(csrf().asHeader().useInvalidToken()),
				403, "INVALID_CSRF_TOKEN");
	}

	@Test
	void readUsesTheSessionAndExcludesAccountData() throws Exception {
		when(goals.read(42L)).thenReturn(new StudyGoalView("Developer", "2030-06-30", 90, "UTC", 4));
		mvc.perform(get(PATH).with(user(student)))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json(BODY.formatted(4), JsonCompareMode.STRICT));
	}

	@Test
	void firstSaveCreatesTheCurrentStudentsGoal() throws Exception {
		expectSave(0, 201);
	}

	@Test
	void updatingReturnsTheNewRevision() throws Exception {
		expectSave(2, 200);
	}

	@Test
	void rejectsOwnerSelectionOnBothMethods() throws Exception {
		reject(get(PATH).with(user(student)).queryParam("studentId", "99"), 400, "INVALID_REQUEST");
		reject(signed(BODY.formatted(0)).queryParam("studentId", "99"), 400, "INVALID_REQUEST");
		reject(signed(BODY.formatted(0).replace("{", "{\"studentId\":99,")), 400, "INVALID_REQUEST");
	}

	@Test
	void rejectsIncompleteOrMalformedJson() throws Exception {
		reject(signed("{"), 400, "INVALID_REQUEST");
		reject(signed("{\"goalRev\":0}"), 400, "INVALID_REQUEST");
		reject(signed("[]"), 400, "INVALID_REQUEST");
	}

	@Test
	void rejectsStringFractionalAndNegativeRevisions() throws Exception {
		for (String revision : new String[] { "\"0\"", "1.5", "-1", "null", "9223372036854775808" }) {
			reject(signed(BODY.replace("%d", revision)), 400, "INVALID_REVISION");
		}
	}

	@Test
	void refusesNonJsonWrites() throws Exception {
		mvc.perform(signed(BODY.formatted(0)).contentType(MediaType.TEXT_PLAIN))
				.andExpect(status().isUnsupportedMediaType());
		verifyNoInteractions(goals);
	}

	@Test
	void studentSpecificUrlsStayUnavailable() throws Exception {
		reject(get("/api/students/99/goal").with(user(student)), 404, "NOT_FOUND");
	}

	private void expectSave(long revision, int expected) throws Exception {
		var update = new StudyGoalUpdate("Developer", LocalDate.of(2030, 6, 30), 90, "UTC", revision);
		when(goals.save(42L, update)).thenReturn(new StudyGoalView("Developer", "2030-06-30", 90, "UTC", revision + 1));
		mvc.perform(signed(BODY.formatted(revision)))
				.andExpect(status().is(expected))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json(BODY.formatted(revision + 1), JsonCompareMode.STRICT));
	}

	private MockHttpServletRequestBuilder signed(String body) {
		return save(body).with(user(student)).with(csrf().asHeader());
	}

	private static MockHttpServletRequestBuilder save(String body) {
		return put(PATH).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private void reject(MockHttpServletRequestBuilder request, int expected, String code) throws Exception {
		mvc.perform(request)
				.andExpect(status().is(expected))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("{\"code\":\"" + code + "\"}", JsonCompareMode.STRICT));
		verifyNoInteractions(goals);
	}
}
