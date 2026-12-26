package io.github.hemantkarache.skillbridge;

import io.github.hemantkarache.skillbridge.identity.Account;
import io.github.hemantkarache.skillbridge.identity.AccountRepository;
import io.github.hemantkarache.skillbridge.profile.Profile;
import io.github.hemantkarache.skillbridge.profile.ProfileRepository;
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
class ProfileRepositoryTest {

	@Autowired
	private ProfileRepository profiles;

	@Autowired
	private AccountRepository accounts;

	@Autowired
	private JdbcTemplate jdbc;

	@PersistenceContext
	private EntityManager entityManager;

	@BeforeEach
	void requireTestDatabase() {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("skillbridge_test");
	}

	@Test
	void savesAndReloadsAnEmptyProfileByAccountId() {
		Account account = saveAccount("new@example.test");
		Long id = account.getStudentId();

		Profile saved = profiles.saveAndFlush(new Profile(account));
		assertThat(saved.getStudentId()).isEqualTo(id);
		entityManager.clear();

		Profile loaded = profiles.findById(id).orElseThrow();
		assertThat(loaded).isNotSameAs(saved);
		assertThat(loaded.getStudentId()).isEqualTo(id);
		assertThat(loaded.getEducation()).isNull();
		assertThat(loaded.getProfileRev()).isZero();
		assertThat(loaded.getSkillRev()).isZero();
		assertThat(profiles.existsById(id)).isTrue();
	}

	@Test
	void accountWithoutAProfileReturnsEmptyEvenWhenAnotherProfileExists() {
		Account other = saveAccount("other@example.test");
		profiles.saveAndFlush(new Profile(other));
		Long id = saveAccount("missing-profile@example.test").getStudentId();
		entityManager.clear();

		assertThat(accounts.existsById(id)).isTrue();
		assertThat(profiles.findById(id)).isEmpty();
		assertThat(profiles.existsById(id)).isFalse();
	}

	@Test
	void findsTheCorrectEducationForEachStudentId() {
		Long firstId = saveAccount("first@example.test").getStudentId();
		Long secondId = saveAccount("second@example.test").getStudentId();
		// Seed distinct summaries directly because profile editing is still pending.
		jdbc.update("""
				INSERT INTO profiles (student_id, education, profile_rev, skill_rev)
				VALUES (?, ?, 1, 0), (?, ?, 1, 0)
				""", firstId, "Computer Engineering", secondId, "Mechanical Engineering");
		entityManager.clear();

		Profile second = profiles.findById(secondId).orElseThrow();
		Profile first = profiles.findById(firstId).orElseThrow();

		assertThat(second.getEducation()).isEqualTo("Mechanical Engineering");
		assertThat(first.getEducation()).isEqualTo("Computer Engineering");
	}

	private Account saveAccount(String email) {
		return accounts.saveAndFlush(new Account(email, "test-only-hash"));
	}
}
