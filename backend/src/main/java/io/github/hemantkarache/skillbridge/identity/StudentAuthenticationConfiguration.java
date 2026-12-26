package io.github.hemantkarache.skillbridge.identity;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
class StudentAuthenticationConfiguration {

	@Bean
	AuthenticationManager studentAuthenticationManager(AccountRepository accounts, PasswordEncoder encoder) {
		UserDetailsService students = emailKey -> {
			Account account = accounts.findByEmailKey(emailKey)
					.orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
			return new StudentPrincipal(account.getStudentId(), account.getEmailKey(),
					account.passwordHashForAuthentication());
		};

		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(students);
		provider.setPasswordEncoder(encoder);
		return new ProviderManager(provider);
	}
}
