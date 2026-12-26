package io.github.hemantkarache.skillbridge.identity;

import java.io.IOException;
import java.util.Map;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.savedrequest.NullRequestCache;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class ApiSecurityConfiguration {

	@Bean
	SecurityFilterChain apiSecurity(HttpSecurity http, JsonMapper json) throws Exception {
		http
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.requestCache(cache -> cache.requestCache(new NullRequestCache()))
				.csrf(csrf -> csrf.csrfTokenRequestHandler(new HeaderCsrfTokenHandler()))
				.authorizeHttpRequests(routes -> routes
						// Preserve the original MVC error status on internal error dispatches.
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers(HttpMethod.GET, "/api/health", "/api/csrf").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/accounts").permitAll()
						.anyRequest().denyAll())
				.exceptionHandling(errors -> errors
						.authenticationEntryPoint((request, response, failure) ->
								writeError(json, response, HttpStatus.NOT_FOUND, "NOT_FOUND"))
						.accessDeniedHandler((request, response, failure) -> {
							if (failure instanceof CsrfException) {
								writeError(json, response, HttpStatus.FORBIDDEN, "INVALID_CSRF_TOKEN");
							} else {
								writeError(json, response, HttpStatus.NOT_FOUND, "NOT_FOUND");
							}
						}));

		return http.build();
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
