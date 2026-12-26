package io.github.hemantkarache.skillbridge.identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AccountController.class, CsrfController.class})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(ApiSecurityConfiguration.class)
class ApiSecurityTest {

	private static final String PATH = "/api/accounts";

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private StudentRegistrationService registration;

	@Test
	void tokenCreatesAnAnonymousSessionAndCannotBeCached() throws Exception {
		mvc.perform(get("/api/csrf"))
				.andExpect(status().isOk())
				.andExpect(unauthenticated())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andExpect(jsonPath("$.sessionId").doesNotExist())
				.andExpect(result -> assertNotNull(result.getRequest().getSession(false)));
	}

	@Test
	void registrationRequiresAToken() throws Exception {
		expectCsrfRejection(post(PATH));
	}

	@Test
	void registrationRejectsAnInvalidHeader() throws Exception {
		expectCsrfRejection(post(PATH).with(csrf().asHeader().useInvalidToken()));
	}

	@Test
	void registrationRejectsATokenSentOnlyAsAParameter() throws Exception {
		expectCsrfRejection(post(PATH).with(csrf()));
	}

	@Test
	void onlyPostIsPublicForAccounts() throws Exception {
		mvc.perform(get(PATH))
				.andExpect(status().isNotFound())
				.andExpect(header().doesNotExist(HttpHeaders.LOCATION))
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("{\"code\":\"NOT_FOUND\"}", JsonCompareMode.STRICT));
		verifyNoInteractions(registration);
	}

	@Test
	void browserRequestsDoNotGetASpringLoginPage() throws Exception {
		mvc.perform(get("/login").accept(MediaType.TEXT_HTML))
				.andExpect(status().isNotFound())
				.andExpect(header().doesNotExist(HttpHeaders.LOCATION))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
	}

	@Test
	@WithMockUser
	void evenASignedInUserCannotAccessUnlistedRoutes() throws Exception {
		mvc.perform(get("/api/unlisted"))
				.andExpect(status().isNotFound())
				.andExpect(content().json("{\"code\":\"NOT_FOUND\"}", JsonCompareMode.STRICT));
	}

	private void expectCsrfRejection(MockHttpServletRequestBuilder request) throws Exception {
		mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content("""
				{"email":"learner@example.test","password":"Fictional student phrase"}
				"""))
				.andExpect(status().isForbidden())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(content().json("{\"code\":\"INVALID_CSRF_TOKEN\"}", JsonCompareMode.STRICT));
		verifyNoInteractions(registration);
	}
}
