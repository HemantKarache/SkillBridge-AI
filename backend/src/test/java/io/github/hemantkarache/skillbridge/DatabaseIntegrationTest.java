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
				WHERE version = '1' AND success = 1
				""", String.class))
				.containsExactly("V1__create_student_tables.sql");

		assertThat(jdbc.queryForList("""
				SELECT table_name FROM information_schema.tables
				WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
				""", String.class))
				.contains("accounts", "profiles", "profile_skills", "study_goals");
	}

}
