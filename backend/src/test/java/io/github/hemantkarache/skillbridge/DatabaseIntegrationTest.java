package io.github.hemantkarache.skillbridge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
class DatabaseIntegrationTest {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void flywayCreatesStudentTablesInTestDatabase() {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class))
				.isEqualTo("skillbridge_test");

		assertThat(jdbc.queryForList("""
				SELECT script FROM flyway_schema_history
				WHERE version IN ('1', '2', '3') AND success = 1 ORDER BY installed_rank
				""", String.class))
				.containsExactly("V1__create_student_tables.sql", "V2__create_confirmed_jobs.sql",
						"V3__create_study_plans.sql");

		assertThat(jdbc.queryForList("""
				SELECT table_name FROM information_schema.tables
				WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
				""", String.class))
				.contains("accounts", "profiles", "profile_skills", "study_goals", "target_jobs", "job_skills",
						"study_plans", "plan_tasks", "plan_gaps", "exercise_completions");
	}

}
