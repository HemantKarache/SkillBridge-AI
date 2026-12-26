package io.github.hemantkarache.skillbridge;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import io.github.hemantkarache.skillbridge.identity.Account;
import io.github.hemantkarache.skillbridge.identity.AccountRepository;
import io.github.hemantkarache.skillbridge.planning.StudyGoal;
import io.github.hemantkarache.skillbridge.planning.StudyGoalRepository;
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
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
@Transactional
class StudyGoalRepositoryTest {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-06-01T00:00:00Z"), ZoneOffset.UTC);
	private static final LocalDate DEADLINE = LocalDate.of(2027, 6, 30);
	private static final String ZONE = "Asia/Kolkata";

	@Autowired
	private StudyGoalRepository goals;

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
	void savesAndReloadsEveryFieldUsingTheAccountId() {
		Account account = saveAccount("goal@example.test");
		Long id = account.getStudentId();
		StudyGoal saved = goals.saveAndFlush(StudyGoal.create(account, " Java Developer ", DEADLINE, 120, ZONE, CLOCK));
		assertThat(saved.getStudentId()).isEqualTo(id);
		entityManager.clear();

		StudyGoal loaded = goals.findById(id).orElseThrow();
		assertThat(loaded).isNotSameAs(saved);
		assertThat(loaded.getStudentId()).isEqualTo(id);
		assertThat(loaded.getTargetRole()).isEqualTo("Java Developer");
		assertThat(loaded.getDeadline()).isEqualTo(DEADLINE);
		assertThat(loaded.getDailyMinutes()).isEqualTo(120);
		assertThat(loaded.getTimeZone()).isEqualTo(ZONE);
		assertThat(loaded.getGoalRev()).isEqualTo(1L);
	}

	@Test
	void returnsEmptyForAnAccountWithoutAGoal() {
		Account other = saveAccount("other@example.test");
		goals.saveAndFlush(StudyGoal.create(other, "Analyst", DEADLINE, 60, ZONE, CLOCK));
		Long id = saveAccount("no-goal@example.test").getStudentId();
		entityManager.clear();

		assertThat(goals.findById(id)).isEmpty();
		assertThat(goals.existsById(id)).isFalse();
	}

	@Test
	void updatingOneStudentsBudgetLeavesTheOtherGoalAlone() {
		Account first = saveAccount("first-goal@example.test");
		Account second = saveAccount("second-goal@example.test");
		goals.save(StudyGoal.create(first, "Developer", DEADLINE, 60, ZONE, CLOCK));
		goals.saveAndFlush(StudyGoal.create(second, "Analyst", DEADLINE, 90, ZONE, CLOCK));
		entityManager.clear();

		StudyGoal goal = goals.findById(first.getStudentId()).orElseThrow();
		goal.revise("Developer", DEADLINE, 120, ZONE, CLOCK);
		goals.flush();
		entityManager.clear();

		StudyGoal updated = goals.findById(first.getStudentId()).orElseThrow();
		StudyGoal unchanged = goals.findById(second.getStudentId()).orElseThrow();
		assertThat(updated.getDailyMinutes()).isEqualTo(120);
		assertThat(updated.getGoalRev()).isEqualTo(2L);
		assertThat(unchanged.getDailyMinutes()).isEqualTo(90);
		assertThat(unchanged.getGoalRev()).isEqualTo(1L);
	}

	@Test
	void rejectedEditCannotLeakIntoTheDatabaseOnFlush() {
		Account account = saveAccount("rejected@example.test");
		StudyGoal goal = goals.saveAndFlush(StudyGoal.create(account, "Developer", DEADLINE, 120, ZONE, CLOCK));
		assertThrows(IllegalArgumentException.class,
				() -> goal.revise("Analyst", DEADLINE.plusDays(2), 0, "UTC", CLOCK));
		goals.flush();
		entityManager.clear();

		StudyGoal original = goals.findById(account.getStudentId()).orElseThrow();
		assertThat(original.getTargetRole()).isEqualTo("Developer");
		assertThat(original.getDeadline()).isEqualTo(DEADLINE);
		assertThat(original.getDailyMinutes()).isEqualTo(120);
		assertThat(original.getTimeZone()).isEqualTo(ZONE);
		assertThat(original.getGoalRev()).isEqualTo(1L);
	}

	@Test
	void readsAnExpiredGoalAndContinuesFromItsSavedRevision() {
		Long id = saveAccount("expired@example.test").getStudentId();
		jdbc.update("""
				INSERT INTO study_goals (student_id, target_role, deadline, daily_minutes, time_zone, goal_rev)
				VALUES (?, 'Developer', '2020-01-01', 60, 'Asia/Kolkata', 7)
				""", id);
		entityManager.clear();

		StudyGoal expired = goals.findById(id).orElseThrow();
		assertThat(expired.getDeadline()).isEqualTo(LocalDate.of(2020, 1, 1));
		assertThat(expired.getGoalRev()).isEqualTo(7L);
		expired.revise("Developer", DEADLINE, 60, ZONE, CLOCK);
		goals.flush();
		entityManager.clear();

		StudyGoal renewed = goals.findById(id).orElseThrow();
		assertThat(renewed.getDeadline()).isEqualTo(DEADLINE);
		assertThat(renewed.getGoalRev()).isEqualTo(8L);
	}

	private Account saveAccount(String email) {
		return accounts.saveAndFlush(new Account(email, "test-only-hash"));
	}
}
