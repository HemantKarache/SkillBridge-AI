package io.github.hemantkarache.skillbridge;

import io.github.hemantkarache.skillbridge.identity.Account;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
@Transactional
class AccountMappingTest {

	@PersistenceContext
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void savesAndReloadsAnAccountUsingTheV1Schema() {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("skillbridge_test");

		Account account = new Account("  Learner@Example.TEST  ", "test-only-hash");
		assertThat(account.getStudentId()).isNull();

		entityManager.persist(account);
		entityManager.flush();
		Long id = account.getStudentId();
		assertThat(id).isPositive();

		// Detach the original object so find() must load a separate instance.
		entityManager.clear();
		Account loaded = entityManager.find(Account.class, id);

		assertThat(loaded).isNotNull().isNotSameAs(account);
		assertThat(loaded.getStudentId()).isEqualTo(id);
		assertThat(loaded.getEmailKey()).isEqualTo("learner@example.test");
		assertThat(loaded.getCreatedAt()).isNotNull().isEqualTo(account.getCreatedAt());
		assertThat(jdbc.queryForObject("SELECT password_hash FROM accounts WHERE student_id = ?",
				String.class, id)).isEqualTo("test-only-hash");
	}
}
