package io.github.hemantkarache.skillbridge;

import io.github.hemantkarache.skillbridge.identity.Account;
import io.github.hemantkarache.skillbridge.profile.Profile;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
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
class ProfileMappingTest {

	@PersistenceContext
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void requireTestDatabase() {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("skillbridge_test");
	}

	@Test
	void emptyProfileSharesTheGeneratedAccountId() {
		Account account = persistAccount();
		Profile profile = new Profile(account);
		entityManager.persist(profile);
		entityManager.flush();

		Long id = account.getStudentId();
		assertThat(id).isPositive();
		assertThat(profile.getStudentId()).isEqualTo(id);

		// Reload from MySQL instead of reusing the object we just saved.
		entityManager.clear();
		Profile loaded = entityManager.find(Profile.class, id);
		assertThat(loaded).isNotNull().isNotSameAs(profile);
		assertThat(loaded.getStudentId()).isEqualTo(id);
		assertThat(loaded.getEducation()).isNull();
		assertThat(loaded.getProfileRev()).isZero();
		assertThat(loaded.getSkillRev()).isZero();
	}

	@Test
	void readsEducationAndDistinctRevisionsFromAnExistingProfile() {
		Account account = persistAccount();
		String education = "Bachelor's degree in Computer Engineering";
		// Distinct values catch swapped revision columns even when both default to zero.
		jdbc.update("INSERT INTO profiles (student_id, education, profile_rev, skill_rev) VALUES (?, ?, ?, ?)",
				account.getStudentId(), education, 5L, 2L);
		entityManager.clear();

		Profile loaded = entityManager.createQuery(
				"select p from Profile p join p.account a where a.emailKey = :email", Profile.class)
				.setParameter("email", account.getEmailKey())
				.getSingleResult();

		assertThat(loaded.getStudentId()).isEqualTo(account.getStudentId());
		assertThat(loaded.getEducation()).isEqualTo(education);
		assertThat(loaded.getProfileRev()).isEqualTo(5L);
		assertThat(loaded.getSkillRev()).isEqualTo(2L);
	}

	@Test
	void removingAProfileKeepsItsAccount() {
		Account account = persistAccount();
		Profile profile = new Profile(account);
		entityManager.persist(profile);
		entityManager.flush();
		Long id = account.getStudentId();
		entityManager.clear();

		entityManager.remove(entityManager.find(Profile.class, id));
		entityManager.flush();
		entityManager.clear();

		assertThat(entityManager.find(Profile.class, id)).isNull();
		assertThat(entityManager.find(Account.class, id)).isNotNull();
	}

	private Account persistAccount() {
		Account account = new Account("profile@example.test", "test-only-hash");
		entityManager.persist(account);
		entityManager.flush();
		return account;
	}
}
