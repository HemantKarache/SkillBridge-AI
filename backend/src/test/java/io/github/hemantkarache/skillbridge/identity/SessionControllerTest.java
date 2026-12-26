package io.github.hemantkarache.skillbridge.identity;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SessionController.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({ApiSecurityConfiguration.class, StudentAuthenticationConfiguration.class, PasswordConfiguration.class})
class SessionControllerTest {

	private static final String PATH = "/api/session";
	private static final String EMAIL = "learner@example.test";
	private static final String BODY = """
			{"email":"  LEARNER@Example.Test  ","password":"Fictional student phrase"}
			""";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private PasswordEncoder encoder;

	@MockitoBean
	private AccountRepository accounts;

	@Test
	void anAnonymousSessionCannotRestoreAStudent() throws Exception {
		mvc.perform(get(PATH).session(new MockHttpSession()))
				.andExpect(status().isUnauthorized())
				.andExpect(header().doesNotExist(HttpHeaders.LOCATION))
				.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Session realm=\"SkillBridge\""))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("{\"code\":\"AUTHENTICATION_REQUIRED\"}", JsonCompareMode.STRICT));
		verifyNoInteractions(accounts);
	}

	@Test
	void loginRequiresTheCsrfHeader() throws Exception {
		expectForbidden(login(BODY));
	}

	@Test
	void loginRejectsAnInvalidCsrfHeader() throws Exception {
		expectForbidden(login(BODY).with(csrf().asHeader().useInvalidToken()));
	}

	@Test
	void logoutRequiresTheCsrfHeader() throws Exception {
		expectForbidden(delete(PATH));
	}

	@Test
	void rejectsMalformedJson() throws Exception {
		expectInvalidRequest("{");
	}

	@Test
	void rejectsANumericPassword() throws Exception {
		expectInvalidRequest("""
				{"email":"learner@example.test","password":123456789012345}
				""");
	}

	@Test
	void rejectsStudentIdsFromTheClient() throws Exception {
		expectInvalidRequest("""
				{"email":"learner@example.test","password":"Fictional student phrase","studentId":42}
				""");
	}

	@Test
	void refusesPlainText() throws Exception {
		mvc.perform(post(PATH).with(csrf().asHeader()).contentType(MediaType.TEXT_PLAIN).content(BODY))
				.andExpect(status().isUnsupportedMediaType());
		verifyNoInteractions(accounts);
	}

	@Test
	void invalidEmailUsesTheSameRejectionAsBadCredentials() throws Exception {
		mvc.perform(login(BODY.replace("LEARNER@Example.Test", "invalid")).with(csrf().asHeader()))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Session realm=\"SkillBridge\""))
				.andExpect(content().json("{\"code\":\"INVALID_CREDENTIALS\"}", JsonCompareMode.STRICT));
		verifyNoInteractions(accounts);
	}

	@Test
	void aDatabaseFailureDoesNotExposeInternalDetails() throws Exception {
		when(accounts.findByEmailKey(EMAIL)).thenThrow(new DataAccessResourceFailureException("Test outage"));
		mvc.perform(login(BODY).with(csrf().asHeader()))
				.andExpect(status().isServiceUnavailable())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("{\"code\":\"AUTHENTICATION_UNAVAILABLE\"}", JsonCompareMode.STRICT));
	}

	@Test
	void normalisesEmailAndRestoresIdentityWithoutRetainingCredentials() throws Exception {
		String hash = encoder.encode("Fictional student phrase");
		Account account = mock(Account.class);
		when(account.getStudentId()).thenReturn(42L);
		when(account.getEmailKey()).thenReturn(EMAIL);
		when(account.passwordHashForAuthentication()).thenReturn(hash);
		when(accounts.findByEmailKey(EMAIL)).thenReturn(Optional.of(account));

		var result = mvc.perform(login(BODY).with(csrf().asHeader()))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("{\"studentId\":42}", JsonCompareMode.STRICT))
				.andReturn();
		var session = (MockHttpSession) result.getRequest().getSession(false);
		assertNotNull(session);
		var context = (SecurityContext) session.getAttribute(
				HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
		assertNotNull(context);
		var authentication = context.getAuthentication();
		assertTrue(authentication.getCredentials() == null, "Password retained");
		assertTrue(((StudentPrincipal) authentication.getPrincipal()).getPassword() == null, "Hash retained");

		mvc.perform(get(PATH).session(session))
				.andExpect(status().isOk())
				.andExpect(content().json("{\"studentId\":42}", JsonCompareMode.STRICT));
	}

	private MockHttpServletRequestBuilder login(String body) {
		return post(PATH).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private void expectForbidden(MockHttpServletRequestBuilder request) throws Exception {
		mvc.perform(request)
				.andExpect(status().isForbidden())
				.andExpect(content().json("{\"code\":\"INVALID_CSRF_TOKEN\"}", JsonCompareMode.STRICT));
		verifyNoInteractions(accounts);
	}

	private void expectInvalidRequest(String body) throws Exception {
		mvc.perform(login(body).with(csrf().asHeader()))
				.andExpect(status().isBadRequest())
				.andExpect(content().json("{\"code\":\"INVALID_REQUEST\"}", JsonCompareMode.STRICT));
		verifyNoInteractions(accounts);
	}
}
