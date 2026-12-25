package io.github.hemantkarache.skillbridge.identity;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {

	// Spring Data derives these queries from the emailKey property.
	Optional<Account> findByEmailKey(String emailKey);

	boolean existsByEmailKey(String emailKey);

	// Use the same normalisation for user input and account creation.
	default Optional<Account> findByEmail(String email) {
		return findByEmailKey(Account.normalizeEmail(email));
	}

	default boolean existsByEmail(String email) {
		return existsByEmailKey(Account.normalizeEmail(email));
	}
}
