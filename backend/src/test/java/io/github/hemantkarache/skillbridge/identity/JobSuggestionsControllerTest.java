package io.github.hemantkarache.skillbridge.identity;

import io.github.hemantkarache.skillbridge.jobs.JobSuggestionsController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(JobSuggestionsController.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(ApiSecurityConfiguration.class)
class JobSuggestionsControllerTest {

	private static final String PATH = "/api/me/job/suggestions";
	private static final String BODY = "{\"description\":\"React.js, React and SQL for Example Company\"}";
	private final StudentPrincipal student = new StudentPrincipal(42, "student@example.test", "test-only");

	@Autowired
	private MockMvc mvc;

	@Test
	void requiresSignInEvenWithAValidToken() throws Exception {
		reject(request(BODY).with(csrf().asHeader()), 401, "AUTHENTICATION_REQUIRED");
	}

	@Test
	void requiresTheSessionTokenInAHeader() throws Exception {
		reject(request(BODY).with(user(student)), 403, "INVALID_CSRF_TOKEN");
		reject(request(BODY).with(user(student)).with(csrf()), 403, "INVALID_CSRF_TOKEN");
		reject(request(BODY).with(user(student)).with(csrf().asHeader().useInvalidToken()), 403, "INVALID_CSRF_TOKEN");
	}

	@Test
	void returnsOnlyCanonicalSuggestionsAndTheirPositions() throws Exception {
		mvc.perform(signed(BODY)).andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("""
						{"skills":[{"name":"React","start":0,"end":8},{"name":"SQL","start":20,"end":23}]}
						""", JsonCompareMode.STRICT));
	}

	@Test
	void unknownSkillsProduceAnEmptyReview() throws Exception {
		mvc.perform(signed("{\"description\":\"Smalltalk\"}")).andExpect(status().isOk())
				.andExpect(content().json("{\"skills\":[]}", JsonCompareMode.STRICT));
	}

	@Test
	void rejectsOwnerAndUnknownFields() throws Exception {
		reject(signed(BODY).queryParam("studentId", "99"), 400, "INVALID_REQUEST");
		reject(signed(BODY.replace("{", "{\"studentId\":99,")), 400, "INVALID_REQUEST");
		reject(signed(BODY.replace("{", "{\"skills\":[],")), 400, "INVALID_REQUEST");
	}

	@Test
	void rejectsMalformedAndNonTextBodiesWithoutEchoingThem() throws Exception {
		for (String json : new String[] { "{", "[]", "{}", "{\"description\":null}", "{\"description\":4}",
				"{\"description\":[\"private text\"]}", "{\"description\":false}" }) {
			reject(signed(json), 400, "INVALID_REQUEST");
		}
	}

	@Test
	void rejectsInvisibleOrInvalidDescriptions() throws Exception {
		for (String value : new String[] { "", "  \\r\\n\\t", "\\u00a0\\u200b\\ufeff", "abc\\u0000", "\\ud800" }) {
			reject(signed("{\"description\":\"" + value + "\"}"), 400, "INVALID_DESCRIPTION");
		}
	}

	@Test
	void limitsCodePointsRatherThanUtf16Units() throws Exception {
		String full = "🚀".repeat(20_000);
		mvc.perform(signed("{\"description\":\"" + full + "\"}")).andExpect(status().isOk());
		reject(signed("{\"description\":\"" + full + "a\"}"), 400, "INVALID_DESCRIPTION");
	}

	@Test
	void refusesOtherMediaTypesAndMethods() throws Exception {
		mvc.perform(signed(BODY).contentType(MediaType.TEXT_PLAIN)).andExpect(status().isUnsupportedMediaType());
		reject(get(PATH).with(user(student)), 404, "NOT_FOUND");
	}

	private MockHttpServletRequestBuilder request(String body) {
		return post(PATH).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private MockHttpServletRequestBuilder signed(String body) {
		return request(body).with(user(student)).with(csrf().asHeader());
	}

	private void reject(MockHttpServletRequestBuilder request, int expected, String code) throws Exception {
		mvc.perform(request)
				.andExpect(status().is(expected))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("{\"code\":\"" + code + "\"}", JsonCompareMode.STRICT));
	}
}
