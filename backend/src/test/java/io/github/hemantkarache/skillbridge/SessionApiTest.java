package io.github.hemantkarache.skillbridge;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import io.github.hemantkarache.skillbridge.identity.StudentRegistrationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {"server.address=127.0.0.1", "server.servlet.session.cookie.secure=false"})
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SessionApiTest {

	private static final String SAMPLE = "  Fictional student phrase 🌱  ";
	private static final String SIGNED_OUT = "{\"code\":\"AUTHENTICATION_REQUIRED\"}";
	private static final String REJECTED = "{\"code\":\"INVALID_CREDENTIALS\"}";
	private static final String FORBIDDEN = "{\"code\":\"INVALID_CSRF_TOKEN\"}";

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper json;

	@Autowired
	private StudentRegistrationService registration;

	private final HttpClient client = HttpClient.newBuilder()
			.proxy(HttpClient.Builder.NO_PROXY)
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(10))
			.build();

	private final String email = newEmail();
	private final Browser browser = new Browser();
	private long studentId;

	@BeforeEach
	void registerInDisposableDatabase(@Autowired JdbcTemplate jdbc) throws Exception {
		assertEquals("skillbridge_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
		studentId = registration.register(email, SAMPLE);
		browser.refreshToken();
	}

	@AfterEach
	void closeClient() {
		client.close();
	}

	@Test
	void loginRotatesTheAnonymousCookieAndRestoresTheStudentOnANewRequest() throws Exception {
		browser.current(401, SIGNED_OUT);
		Browser oldSession = new Browser();
		oldSession.cookie = browser.cookie;

		browser.login("  " + email.toUpperCase(Locale.ROOT) + "  ", SAMPLE, 200, identity(studentId));
		assertNotNull(browser.cookie);
		assertFalse(oldSession.cookie.equals(browser.cookie), "Login must change the session ID");
		browser.current(200, identity(studentId));
		oldSession.current(401, SIGNED_OUT);
	}

	@Test
	void wrongPasswordAndUnknownEmailGiveTheSameResponseAndAllowRetry() throws Exception {
		browser.login(email, SAMPLE.strip(), 401, REJECTED);
		browser.current(401, SIGNED_OUT);
		browser.login(newEmail(), SAMPLE, 401, REJECTED);
		browser.current(401, SIGNED_OUT);
		browser.login(email, SAMPLE, 200, identity(studentId));
	}

	@Test
	void loginClearsTheOldTokenAndLogoutInvalidatesTheAuthenticatedCookie() throws Exception {
		browser.login(email, SAMPLE, 200, identity(studentId));
		browser.logout(403, FORBIDDEN);
		browser.current(200, identity(studentId));

		browser.refreshToken();
		Browser signedIn = browser.copy();
		var response = browser.logout(204, "");
		// Check both sides even if cookie deletion fails. Each replay starts with the original cookie.
		assertAll("Logout",
				() -> browser.assertCookieExpired(response),
				() -> signedIn.copy().current(401, SIGNED_OUT),
				() -> signedIn.copy().login(email, SAMPLE, 403, FORBIDDEN));

		browser.refreshToken();
		browser.current(401, SIGNED_OUT);
		browser.login(email, SAMPLE, 200, identity(studentId));
	}

	@Test
	void aSecondLoginCannotSwitchAnAuthenticatedBrowserToAnotherAccount() throws Exception {
		String other = newEmail();
		registration.register(other, SAMPLE);
		browser.login(email, SAMPLE, 200, identity(studentId));
		browser.refreshToken();
		browser.login(other, SAMPLE, 409, "{\"code\":\"ALREADY_SIGNED_IN\"}");
		browser.current(200, identity(studentId));
	}

	@Test
	void twoStudentsHaveIndependentSessionsAndCannotUseEachOthersTokens() throws Exception {
		String otherEmail = newEmail();
		long otherId = registration.register(otherEmail, SAMPLE);
		Browser other = new Browser();
		other.refreshToken();
		other.login(otherEmail, SAMPLE, 200, identity(otherId));
		other.refreshToken();

		browser.login(email, SAMPLE, 200, identity(studentId));
		browser.refreshToken();
		String ownToken = browser.token;
		browser.token = other.token;
		browser.logout(403, FORBIDDEN);
		browser.current(200, identity(studentId));
		browser.token = ownToken;
		browser.logout(204, "");
		other.current(200, identity(otherId));
	}

	private static String newEmail() {
		return UUID.randomUUID() + "@example.test";
	}

	private static String identity(long id) {
		return "{\"studentId\":" + id + "}";
	}

	// Keep the cookie and masked token separate so tests can replay a previous session.
	private final class Browser {
		private String cookie;
		private String token;

		void refreshToken() throws Exception {
			var response = send(request("/api/csrf").GET());
			assertEquals(200, response.statusCode());
			assertNotNull(cookie);
			var body = json.readTree(response.body());
			assertEquals("X-CSRF-TOKEN", body.get("headerName").asString());
			token = body.get("token").asString();
			assertFalse(token.isBlank());
		}

		void current(int status, String body) throws Exception {
			expect(send(request("/api/session").GET()), status, body);
		}

		void login(String address, String password, int status, String body) throws Exception {
			byte[] data = json.writeValueAsBytes(Map.of("email", address, "password", password));
			var post = request("/api/session").header("X-CSRF-TOKEN", token)
					.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(data));
			expect(send(post), status, body);
		}

		Browser copy() {
			Browser copy = new Browser();
			copy.cookie = cookie;
			copy.token = token;
			return copy;
		}

		HttpResponse<byte[]> logout(int status, String body) throws Exception {
			var delete = request("/api/session").header("X-CSRF-TOKEN", token).DELETE();
			var response = send(delete);
			expect(response, status, body);
			return response;
		}

		void assertCookieExpired(HttpResponse<byte[]> response) {
			var headers = response.headers().allValues("Set-Cookie").stream()
					.filter(header -> header.startsWith("JSESSIONID=")).toList();
			// Report only counts and missing attributes, never the cookie value.
			assertEquals(1, headers.size(), "Expected one JSESSIONID header on logout");
			String header = headers.getFirst();
			assertTrue(header.startsWith("JSESSIONID=;"), "Session cookie value must be empty");
			assertTrue(hasAttribute(header, "Path=/"), "Expiry must match the session path");
			assertTrue(hasAttribute(header, "Max-Age=0"), "Missing immediate cookie expiry");
			assertTrue(cookie == null, "Expected an expired session cookie");
		}

		private boolean hasAttribute(String header, String attribute) {
			return Arrays.stream(header.split(";")).skip(1).map(String::strip)
					.anyMatch(attribute::equalsIgnoreCase);
		}

		private HttpRequest.Builder request(String path) {
			var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
					.timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
			if (cookie != null) {
				builder.header("Cookie", cookie);
			}
			return builder;
		}

		private HttpResponse<byte[]> send(HttpRequest.Builder builder) throws Exception {
			var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
			for (String header : response.headers().allValues("Set-Cookie")) {
				if (header.startsWith("JSESSIONID=")) {
					cookie = hasAttribute(header, "Max-Age=0") ? null : header.split(";", 2)[0];
				}
			}
			assertEquals("no-store", response.headers().firstValue("Cache-Control").orElse(""));
			return response;
		}

		private void expect(HttpResponse<byte[]> response, int code, String expected) {
			assertEquals(code, response.statusCode());
			if (code == 204) {
				assertEquals(0, response.body().length);
			} else {
				// Never print response bodies on assertion failures.
				assertTrue(json.readTree(expected).equals(json.readTree(response.body())), "Unexpected session JSON");
			}
		}
	}
}
