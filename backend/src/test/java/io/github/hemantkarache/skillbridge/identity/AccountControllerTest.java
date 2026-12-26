package io.github.hemantkarache.skillbridge.identity;

import java.util.Map;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AccountController.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(ApiSecurityConfiguration.class)
class AccountControllerTest {

	private static final String PATH = "/api/accounts";
	private static final String EMAIL = " Learner@Example.TEST ";
	private static final String SAMPLE = "  A fictional phrase for testing  ";
	private static final String BODY = """
			{"email":" Learner@Example.TEST ","password":"  A fictional phrase for testing  "}
			""";

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private StudentRegistrationService registration;

	@Test
	void forwardsExactStringsAndReturnsOnlyTheGeneratedId() throws Exception {
		when(registration.register(EMAIL, SAMPLE)).thenReturn(42L);

		mvc.perform(post(PATH).with(csrf().asHeader()).contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isCreated())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(unauthenticated())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(content().json("{\"studentId\":42}", JsonCompareMode.STRICT));

		verify(registration).register(EMAIL, SAMPLE);
	}

	@Test
	void returnsOnlyAStableConflictCodeForDuplicateEmail() throws Exception {
		when(registration.register(EMAIL, SAMPLE)).thenThrow(new DuplicateEmailException());

		mvc.perform(post(PATH).with(csrf().asHeader()).contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isConflict())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(content().json("{\"code\":\"REGISTRATION_CONFLICT\"}", JsonCompareMode.STRICT));
	}

	@Test
	void excludesValidationExceptionDetailsFromTheResponse() throws Exception {
		when(registration.register(EMAIL, SAMPLE)).thenThrow(new InvalidRegistrationException(
				InvalidRegistrationException.Code.INVALID_PASSWORD, "Private diagnostic detail"));

		mvc.perform(post(PATH).with(csrf().asHeader()).contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isBadRequest())
				.andExpect(content().json("{\"code\":\"INVALID_PASSWORD\"}", JsonCompareMode.STRICT));
	}

	@Test
	void rejectsBrokenJsonWithoutEchoingInput() throws Exception {
		expectInvalidRequest("{\"password\":\"fictional unfinished text");
	}

	@Test
	void rejectsAMissingPassword() throws Exception {
		expectInvalidRequest("{\"email\":\"student@example.test\"}");
	}

	@Test
	void rejectsNullEmail() throws Exception {
		expectInvalidRequest("{\"email\":null,\"password\":\"Fictional sample phrase\"}");
	}

	@Test
	void rejectsNumericPasswordsInsteadOfConvertingThemToStrings() throws Exception {
		expectInvalidRequest("{\"email\":\"student@example.test\",\"password\":123456789012345}");
	}

	@Test
	void rejectsAClientSuppliedStudentId() throws Exception {
		expectInvalidRequest("""
				{"email":"student@example.test","password":"Fictional sample phrase","studentId":42}
				""");
	}

	@Test
	void rejectsPlainTextBeforeCallingTheService() throws Exception {
		mvc.perform(post(PATH).with(csrf().asHeader()).contentType(MediaType.TEXT_PLAIN).content(BODY))
				.andExpect(status().isUnsupportedMediaType());
		verifyNoInteractions(registration);
	}

	@Test
	void rejectsAnUnsupportedResponseTypeBeforeCreatingAnAccount() throws Exception {
		mvc.perform(post(PATH).with(csrf().asHeader()).contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.TEXT_PLAIN).content(BODY))
				.andExpect(status().isNotAcceptable());
		verifyNoInteractions(registration);
	}

	@Test
	void requestStringRepresentationRedactsBothFields() {
		var request = new RegistrationRequest(Map.of("email", EMAIL, "password", SAMPLE));
		assertEquals("RegistrationRequest[redacted]", request.toString());
	}

	private void expectInvalidRequest(String body) throws Exception {
		mvc.perform(post(PATH).with(csrf().asHeader()).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest())
				.andExpect(content().json("{\"code\":\"INVALID_REQUEST\"}", JsonCompareMode.STRICT));
		verifyNoInteractions(registration);
	}
}
