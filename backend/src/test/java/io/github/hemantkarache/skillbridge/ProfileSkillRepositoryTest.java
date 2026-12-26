package io.github.hemantkarache.skillbridge;

import java.sql.SQLException;

import io.github.hemantkarache.skillbridge.identity.Account;
import io.github.hemantkarache.skillbridge.profile.Profile;
import io.github.hemantkarache.skillbridge.profile.ProfileSkill;
import io.github.hemantkarache.skillbridge.profile.ProfileSkillId;
import io.github.hemantkarache.skillbridge.profile.ProfileSkillRepository;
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
class ProfileSkillRepositoryTest {

	@Autowired
	private ProfileSkillRepository skills;

	@PersistenceContext
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void requireTestDatabase() {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("skillbridge_test");
	}

	@Test
	void savesTheSharedStudentIdAndFindsAnAliasByItsCanonicalName() {
		Profile profile = saveProfile("alias@example.test");
		Long id = profile.getStudentId();
		ProfileSkill skill = new ProfileSkill(profile, "  React.js  ");
		assertThat(skill.isNew()).isTrue();
		skills.saveAndFlush(skill);
		assertThat(skill.isNew()).isFalse();
		entityManager.clear();

		ProfileSkill loaded = skills.findById(ProfileSkillId.forName(id, "REACT")).orElseThrow();
		assertThat(loaded).isNotSameAs(skill);
		assertThat(loaded.isNew()).isFalse();
		assertThat(loaded.getEnteredName()).isEqualTo("React.js");
		assertThat(jdbc.queryForObject(
				"SELECT entered_name FROM profile_skills WHERE student_id = ? AND skill_key = ?",
				String.class, id, "react")).isEqualTo("React.js");
	}

	@Test
	void listsOnlyOneStudentsSkillsInKeyOrder() {
		Profile first = saveProfile("first@example.test");
		Profile second = saveProfile("second@example.test");
		assertThat(skills.findAllByStudentId(first.getStudentId())).isEmpty();

		skills.save(new ProfileSkill(first, "SQL"));
		skills.save(new ProfileSkill(first, "Java"));
		skills.save(new ProfileSkill(second, "JAVA"));
		skills.saveAndFlush(new ProfileSkill(second, "Git"));
		entityManager.clear();

		assertThat(skills.findAllByStudentId(first.getStudentId()))
				.extracting(ProfileSkill::getEnteredName).containsExactly("Java", "SQL");
		assertThat(skills.findAllByStudentId(second.getStudentId()))
				.extracting(ProfileSkill::getEnteredName).containsExactly("Git", "JAVA");
	}

	@Test
	void deletingOneStudentsSkillKeepsTheProfileAndTheOtherStudentsSkill() {
		Profile first = saveProfile("first@example.test");
		Profile second = saveProfile("second@example.test");
		skills.save(new ProfileSkill(first, "Java"));
		skills.saveAndFlush(new ProfileSkill(second, "Java"));
		ProfileSkillId target = ProfileSkillId.forName(first.getStudentId(), "java");
		entityManager.clear();

		skills.deleteById(target);
		skills.flush();
		entityManager.clear();

		assertThat(skills.findById(target)).isEmpty();
		assertThat(entityManager.find(Profile.class, first.getStudentId())).isNotNull();
		assertThat(skills.existsById(ProfileSkillId.forName(second.getStudentId(), "java"))).isTrue();
	}

	@Test
	void duplicateInsertCannotOverwriteTheOriginalSpelling() {
		Profile profile = saveProfile("duplicate@example.test");
		Long id = profile.getStudentId();
		skills.saveAndFlush(new ProfileSkill(profile, "React.js"));
		// Clear the first object so MySQL itself receives the duplicate insert.
		entityManager.clear();
		Profile reloaded = entityManager.find(Profile.class, id);
		ProfileSkill duplicate = new ProfileSkill(reloaded, "React");

		DataIntegrityViolationException failure = assertThrows(DataIntegrityViolationException.class,
				() -> skills.saveAndFlush(duplicate));

		assertThat(failure.getMostSpecificCause()).isInstanceOfSatisfying(SQLException.class,
				sql -> assertThat(sql.getErrorCode()).isEqualTo(1062));
	}

	private Profile saveProfile(String email) {
		Account account = new Account(email, "test-only-hash");
		entityManager.persist(account);
		Profile profile = new Profile(account);
		entityManager.persist(profile);
		entityManager.flush();
		return profile;
	}
}
