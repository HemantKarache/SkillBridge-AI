package io.github.hemantkarache.skillbridge.identity;

import java.util.List;

import io.github.hemantkarache.skillbridge.profile.ProfileController;
import io.github.hemantkarache.skillbridge.profile.ProfileService;
import io.github.hemantkarache.skillbridge.profile.ProfileUpdate;
import io.github.hemantkarache.skillbridge.profile.ProfileView;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProfileController.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(ApiSecurityConfiguration.class)
class ProfileControllerTest {

	private static final String PATH = "/api/me/profile";
	private static final String BODY = """
			{"profileRev":2,"education":"BE","skills":["Java"]}
			""";
	private static final String RESULT = """
			{"education":"BE","skills":["Java"],"profileRev":3,"skillRev":1}
			""";
	private static final ProfileView SAVED = new ProfileView("BE", List.of("Java"), 3, 1);

	private final StudentPrincipal student = new StudentPrincipal(42, "student@example.test", "test-only");

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private ProfileService profiles;

	@Test
	void anonymousReadRequiresSignIn() throws Exception {
		reject(get(PATH), 401, "AUTHENTICATION_REQUIRED");
	}

	@Test
	void csrfAloneCannotAuthoriseASave() throws Exception {
		reject(save(BODY).with(csrf().asHeader()), 401, "AUTHENTICATION_REQUIRED");
	}

	@Test
	void signedInSaveRequiresTheCsrfHeader() throws Exception {
		reject(save(BODY).with(user(student)), 403, "INVALID_CSRF_TOKEN");
	}

	@Test
	void signedInSaveRejectsAnInvalidToken() throws Exception {
		reject(save(BODY).with(user(student)).with(csrf().asHeader().useInvalidToken()), 403, "INVALID_CSRF_TOKEN");
	}

	@Test
	void readUsesTheSessionAndReturnsOnlyProfileFields() throws Exception {
		when(profiles.read(42L)).thenReturn(SAVED);
		mvc.perform(get(PATH).with(user(student)))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json(RESULT, JsonCompareMode.STRICT));
	}

	@Test
	void saveUsesTheSessionAndReturnsTheUpdatedRevisions() throws Exception {
		when(profiles.update(eq(42L), any(ProfileUpdate.class))).thenReturn(SAVED);
		mvc.perform(signedSave(BODY))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json(RESULT, JsonCompareMode.STRICT));
	}

	@Test
	void refusesAnOwnerInTheQueryStringOnEitherMethod() throws Exception {
		reject(get(PATH).with(user(student)).queryParam("studentId", "99"), 400, "INVALID_REQUEST");
		reject(signedSave(BODY).queryParam("studentId", "99"), 400, "INVALID_REQUEST");
	}

	@Test
	void refusesAnOwnerInTheRequestBody() throws Exception {
		reject(signedSave("""
				{"studentId":99,"education":"BE","skills":[],"profileRev":2}
				"""), 400, "INVALID_REQUEST");
	}

	@Test
	void malformedAndIncompleteBodiesCannotClearAProfile() throws Exception {
		reject(signedSave("{"), 400, "INVALID_REQUEST");
		reject(signedSave("{\"profileRev\":2}"), 400, "INVALID_REQUEST");
	}

	@Test
	void validationErrorsDoNotEchoRejectedValues() throws Exception {
		reject(signedSave(BODY.replace("\"Java\"", "42")), 400, "INVALID_SKILLS");
		reject(signedSave(BODY.replace("\"BE\"", "false")), 400, "INVALID_EDUCATION");
		reject(signedSave(BODY.replace(":2", ":\"2\"")), 400, "INVALID_REVISION");
	}

	@Test
	void refusesNonJsonInput() throws Exception {
		mvc.perform(signedSave(BODY).contentType(MediaType.TEXT_PLAIN))
				.andExpect(status().isUnsupportedMediaType());
		verifyNoInteractions(profiles);
	}

	@Test
	void studentSpecificUrlsRemainUnavailable() throws Exception {
		reject(get("/api/students/99/profile").with(user(student)), 404, "NOT_FOUND");
	}

	private MockHttpServletRequestBuilder signedSave(String body) {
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
		verifyNoInteractions(profiles);
	}
}
