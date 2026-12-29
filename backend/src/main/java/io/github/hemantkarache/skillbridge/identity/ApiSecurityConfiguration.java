package io.github.hemantkarache.skillbridge.identity;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class ApiSecurityConfiguration {

	@Bean
	SecurityContextRepository studentContexts() {
		return new DelegatingSecurityContextRepository(
				new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());
	}

	@Bean
	CsrfTokenRepository csrfTokens() {
		return new HttpSessionCsrfTokenRepository();
	}

	@Bean
	SessionAuthenticationStrategy studentLoginStrategy(CsrfTokenRepository tokens) {
		CsrfAuthenticationStrategy refreshCsrf = new CsrfAuthenticationStrategy(tokens);
		refreshCsrf.setRequestHandler(new HeaderCsrfTokenHandler());
		return new CompositeSessionAuthenticationStrategy(List.of(
				new ChangeSessionIdAuthenticationStrategy(), refreshCsrf));
	}

	@Bean
	SecurityFilterChain apiSecurity(HttpSecurity http, JsonMapper json, SecurityContextRepository contexts,
			CsrfTokenRepository tokens) throws Exception {
		var paths = PathPatternRequestMatcher.withDefaults();
		var privateRoutes = new OrRequestMatcher(
				paths.matcher(HttpMethod.GET, SessionController.PATH),
				paths.matcher(HttpMethod.GET, "/api/me/profile"),
				paths.matcher(HttpMethod.PUT, "/api/me/profile"),
				paths.matcher(HttpMethod.GET, "/api/me/goal"),
				paths.matcher(HttpMethod.PUT, "/api/me/goal"),
				paths.matcher(HttpMethod.GET, "/api/me/job"),
				paths.matcher(HttpMethod.GET, "/api/me/skill-gap"),
				paths.matcher(HttpMethod.GET, "/api/me/plan"),
				paths.matcher(HttpMethod.POST, "/api/me/plan/preview"),
				paths.matcher(HttpMethod.PUT, "/api/me/plan"),
				paths.matcher(HttpMethod.PUT, "/api/me/plan/tasks/{taskId}/completion"),
				paths.matcher(HttpMethod.PUT, "/api/me/job"),
				paths.matcher(HttpMethod.POST, "/api/me/job/suggestions"));
		http
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.securityContext(security -> security.securityContextRepository(contexts).requireExplicitSave(true))
				.requestCache(cache -> cache.requestCache(new NullRequestCache()))
				.csrf(csrf -> csrf.csrfTokenRepository(tokens).csrfTokenRequestHandler(new HeaderCsrfTokenHandler()))
				.logout(logout -> logout
						.logoutRequestMatcher(paths.matcher(HttpMethod.DELETE, SessionController.PATH))
						.invalidateHttpSession(true)
						.clearAuthentication(true)
						.logoutSuccessHandler((request, response, authentication) -> {
							response.addHeader(HttpHeaders.SET_COOKIE, expiredSessionCookie(request).toString());
							response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
							response.setStatus(HttpStatus.NO_CONTENT.value());
						}))
				.authorizeHttpRequests(routes -> routes
						// Preserve the original MVC error status on internal error dispatches.
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers(HttpMethod.GET, "/api/health", "/api/csrf").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/accounts", SessionController.PATH).permitAll()
						.requestMatchers(privateRoutes).authenticated()
						.anyRequest().denyAll())
				.exceptionHandling(errors -> errors
						.authenticationEntryPoint((request, response, failure) -> {
							if (privateRoutes.matches(request)) {
								response.setHeader(HttpHeaders.WWW_AUTHENTICATE, SessionController.CHALLENGE);
								writeError(json, response, HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED");
							} else {
								writeError(json, response, HttpStatus.NOT_FOUND, "NOT_FOUND");
							}
						})
						.accessDeniedHandler((request, response, failure) -> {
							if (failure instanceof CsrfException) {
								writeError(json, response, HttpStatus.FORBIDDEN, "INVALID_CSRF_TOKEN");
							} else {
								writeError(json, response, HttpStatus.NOT_FOUND, "NOT_FOUND");
							}
						}));

		return http.build();
	}

	// Expire the browser cookie in the same scope after Spring invalidates the server session.
	private static ResponseCookie expiredSessionCookie(HttpServletRequest request) {
		var config = request.getServletContext().getSessionCookieConfig();
		String name = config.getName() == null ? "JSESSIONID" : config.getName();
		String path = config.getPath() == null ? request.getContextPath() : config.getPath();
		return ResponseCookie.from(name, "")
				.path(path.isEmpty() ? "/" : path)
				.domain(config.getDomain())
				.maxAge(0)
				.httpOnly(true)
				.secure(config.isSecure() || request.isSecure())
				.sameSite("Lax")
				.build();
	}

	// Security filters can reject a request before MVC exception handlers run.
	private static void writeError(JsonMapper json, HttpServletResponse response,
			HttpStatus status, String code) throws IOException {
		response.setStatus(status.value());
		response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		json.writeValue(response.getOutputStream(), Map.of("code", code));
	}
}
