package io.github.hemantkarache.skillbridge;

import java.sql.SQLException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
@Transactional
class DatabaseConstraintTest {

	// MySQL error numbers distinguish the intended rejection from unrelated SQL failures.
	private static final int DUPLICATE_KEY = 1062;
	private static final int PARENT_REFERENCED = 1451;
	private static final int MISSING_PARENT = 1452;
	private static final int CHECK_VIOLATION = 3819;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void requireTestDatabase() {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class))
				.isEqualTo("skillbridge_test");
	}

	@Test
	void emailKeyMustBeUnique() {
		addAccount("student@example.test");

		expectViolation(DUPLICATE_KEY, "uq_account_email", () -> addAccount("student@example.test"));
	}

	@Test
	void emailKeyCannotBeBlank() {
		expectViolation(CHECK_VIOLATION, "ck_accounts_email", () -> addAccount("   "));
	}

	@Test
	void profileRequiresAnAccount() {
		expectViolation(MISSING_PARENT, "fk_profiles_accounts", () -> addProfile(-1, 0, 0));
	}

	@Test
	void accountCanHaveOnlyOneProfile() {
		long id = studentWithProfile("student@example.test");

		expectViolation(DUPLICATE_KEY, "PRIMARY", () -> addProfile(id, 1, 0));
	}

	@ParameterizedTest
	@CsvSource({ "0, 1", "0, -1" })
	void skillRevisionMustBeBetweenZeroAndProfileRevision(int profileRev, int skillRev) {
		long id = addAccount("student@example.test");

		expectViolation(CHECK_VIOLATION, "ck_profiles_revs", () -> addProfile(id, profileRev, skillRev));
	}

	@Test
	void skillKeyMustBeUniqueWithinEachProfile() {
		long first = studentWithProfile("first@example.test");
		long second = studentWithProfile("second@example.test");
		addSkill(first, "java", "Java");
		addSkill(first, "sql", "SQL");
		addSkill(second, "java", "Java");

		expectViolation(DUPLICATE_KEY, "PRIMARY", () -> addSkill(first, "java", "JAVA"));
	}

	@Test
	void skillRequiresAProfileEvenWhenTheAccountExists() {
		long id = addAccount("student@example.test");

		expectViolation(MISSING_PARENT, "fk_profile_skills_profiles", () -> addSkill(id, "java", "Java"));
	}

	@Test
	void skillKeyCannotBeBlank() {
		long id = studentWithProfile("student@example.test");

		expectViolation(CHECK_VIOLATION, "ck_profile_skills_key", () -> addSkill(id, "   ", "Java"));
	}

	@Test
	void enteredSkillNameCannotBeBlank() {
		long id = studentWithProfile("student@example.test");

		expectViolation(CHECK_VIOLATION, "ck_profile_skills_name", () -> addSkill(id, "java", "   "));
	}

	@Test
	void studyGoalRequiresAnAccount() {
		expectViolation(MISSING_PARENT, "fk_study_goals_accounts", () -> addGoal(-1, "Developer", 60, 1));
	}

	@Test
	void accountCanHaveOnlyOneStudyGoal() {
		long id = addAccount("student@example.test");
		addGoal(id, "Developer", 60, 1);

		expectViolation(DUPLICATE_KEY, "PRIMARY", () -> addGoal(id, "Analyst", 90, 1));
	}

	@ParameterizedTest
	@ValueSource(ints = { 1, 1440 })
	void dailyMinutesAcceptBothLimits(int minutes) {
		long id = addAccount("student@example.test");
		addGoal(id, "Developer", minutes, 1);

		assertThat(jdbc.queryForObject("SELECT daily_minutes FROM study_goals WHERE student_id = ?",
				Integer.class, id)).isEqualTo(minutes);
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 1441 })
	void dailyMinutesRejectValuesOutsideTheLimits(int minutes) {
		long id = addAccount("student@example.test");

		expectViolation(CHECK_VIOLATION, "ck_study_goals_minutes", () -> addGoal(id, "Developer", minutes, 1));
	}

	@Test
	void targetRoleCannotBeBlank() {
		long id = addAccount("student@example.test");

		expectViolation(CHECK_VIOLATION, "ck_study_goals_role", () -> addGoal(id, "   ", 60, 1));
	}

	@Test
	void goalRevisionMustBePositive() {
		long id = addAccount("student@example.test");

		expectViolation(CHECK_VIOLATION, "ck_study_goals_rev", () -> addGoal(id, "Developer", 60, 0));
	}

	@Test
	void deletingAnAccountWithAProfileIsBlocked() {
		long id = studentWithProfile("student@example.test");

		expectViolation(PARENT_REFERENCED, "fk_profiles_accounts",
				() -> jdbc.update("DELETE FROM accounts WHERE student_id = ?", id));
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void failedProfileInsertRollsBackTheAccount(@Autowired PlatformTransactionManager manager) {
		// End the transaction before checking the result, independently of test cleanup.
		String email = "rollback@example.test";
		TransactionTemplate transaction = new TransactionTemplate(manager);

		expectViolation(CHECK_VIOLATION, "ck_profiles_revs", () ->
				transaction.executeWithoutResult(status -> {
					long id = addAccount(email);
					addProfile(id, 0, 1);
				}));

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM accounts WHERE email_key = ?",
				Long.class, email)).isZero();
	}

	private static void expectViolation(int code, String constraint, Executable operation) {
		DataAccessException error = assertThrows(DataAccessException.class, operation);
		assertThat(error.getCause()).isInstanceOfSatisfying(SQLException.class, sql -> {
			assertThat(sql.getErrorCode()).isEqualTo(code);
			assertThat(sql.getMessage()).contains(constraint);
		});
	}

	private long addAccount(String email) {
		jdbc.update("""
				INSERT INTO accounts (email_key, password_hash, created_at)
				VALUES (?, 'test-only-hash', UTC_TIMESTAMP(6))
				""", email);
		return jdbc.queryForObject("SELECT student_id FROM accounts WHERE email_key = ?", Long.class, email);
	}

	private long studentWithProfile(String email) {
		long id = addAccount(email);
		addProfile(id, 0, 0);
		return id;
	}

	private void addProfile(long id, int profileRev, int skillRev) {
		jdbc.update("""
				INSERT INTO profiles (student_id, profile_rev, skill_rev)
				VALUES (?, ?, ?)
				""", id, profileRev, skillRev);
	}

	private void addSkill(long id, String key, String name) {
		jdbc.update("""
				INSERT INTO profile_skills (student_id, skill_key, entered_name)
				VALUES (?, ?, ?)
				""", id, key, name);
	}

	private void addGoal(long id, String role, int minutes, int revision) {
		jdbc.update("""
				INSERT INTO study_goals (student_id, target_role, deadline, daily_minutes, time_zone, goal_rev)
				VALUES (?, ?, '2030-06-30', ?, 'Asia/Kolkata', ?)
				""", id, role, minutes, revision);
	}

}
