package io.github.hemantkarache.skillbridge;

import java.sql.SQLException;

import io.github.hemantkarache.skillbridge.identity.Account;
import io.github.hemantkarache.skillbridge.identity.AccountRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
@Transactional
class AccountRepositoryTest {

	@Autowired
	private AccountRepository accounts;

	@PersistenceContext
	private EntityManager entityManager;

	@BeforeEach
	void requireTestDatabase(@Autowired JdbcTemplate jdbc) {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("skillbridge_test");
	}

	@Test
	void findsSavedAccountByGeneratedStudentId() {
		Account saved = accounts.saveAndFlush(new Account("student@example.test", "test-only-hash"));
		assertThat(saved.getStudentId()).isPositive();
		entityManager.clear();

		Account loaded = accounts.findById(saved.getStudentId()).orElseThrow();

		assertThat(loaded).isNotSameAs(saved);
		assertThat(loaded.getEmailKey()).isEqualTo("student@example.test");
	}

	@Test
	void findsOnlyTheAccountMatchingTheEmailKey() {
		accounts.save(new Account("first@example.test", "test-only-hash"));
		Account second = accounts.saveAndFlush(new Account("second@example.test", "test-only-hash"));
		entityManager.clear();

		Account found = accounts.findByEmailKey("second@example.test").orElseThrow();

		assertThat(found.getStudentId()).isEqualTo(second.getStudentId());
	}

	@Test
	void missingEmailReturnsEmptyAndFalseEvenWhenOtherAccountsExist() {
		accounts.saveAndFlush(new Account("existing@example.test", "test-only-hash"));

		assertThat(accounts.findByEmailKey("missing@example.test")).isEmpty();
		assertThat(accounts.existsByEmailKey("missing@example.test")).isFalse();
	}

	@Test
	void emailLookupsUseTheSameNormalisationAsAccountCreation() {
		Account saved = accounts.saveAndFlush(new Account("  Learner@Example.TEST ", "test-only-hash"));
		entityManager.clear();

		Account found = accounts.findByEmail(" LEARNER@example.test  ").orElseThrow();

		assertThat(found.getStudentId()).isEqualTo(saved.getStudentId());
		assertThat(found.getEmailKey()).isEqualTo("learner@example.test");
		assertThat(accounts.existsByEmail(" learner@EXAMPLE.TEST ")).isTrue();
	}

	@Test
	void existenceCheckReflectsCreationAndDeletion() {
		String key = "temporary@example.test";
		assertThat(accounts.existsByEmailKey(key)).isFalse();

		Account saved = accounts.saveAndFlush(new Account(key, "test-only-hash"));
		assertThat(accounts.existsByEmailKey(key)).isTrue();

		accounts.delete(saved);
		accounts.flush();
		assertThat(accounts.existsByEmailKey(key)).isFalse();
	}

	@Test
	void databaseRejectsDuplicateNormalisedEmailWithoutAnExistenceCheck() {
		accounts.saveAndFlush(new Account("learner@example.test", "first-test-hash"));
		Account duplicate = new Account("  LEARNER@example.test ", "second-test-hash");

		DataIntegrityViolationException failure = assertThrows(DataIntegrityViolationException.class,
				() -> accounts.saveAndFlush(duplicate));

		// MySQL error 1062 identifies a duplicate key.
		assertThat(failure.getMostSpecificCause()).isInstanceOfSatisfying(SQLException.class,
				sql -> assertThat(sql.getErrorCode()).isEqualTo(1062));
	}
}
