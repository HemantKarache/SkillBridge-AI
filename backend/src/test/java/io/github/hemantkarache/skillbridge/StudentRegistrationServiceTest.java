package io.github.hemantkarache.skillbridge;

import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import io.github.hemantkarache.skillbridge.identity.Account;
import io.github.hemantkarache.skillbridge.identity.AccountRepository;
import io.github.hemantkarache.skillbridge.identity.DuplicateEmailException;
import io.github.hemantkarache.skillbridge.identity.StudentRegistrationService;
import io.github.hemantkarache.skillbridge.profile.ProfileService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

@SpringBootTest
@ActiveProfiles("test")
@Import(MySqlTestConfiguration.class)
// No test transaction. Each assertion observes the result after the service returns or throws.
class StudentRegistrationServiceTest {

	private static final String SAMPLE = "  Fictional student phrase  ";
	private static final String OTHER = "Another fictional phrase";

	@Autowired
	private StudentRegistrationService registration;

	@Autowired
	private PasswordEncoder encoder;

	@Autowired
	private JdbcTemplate jdbc;

	private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
	private final ListAppender<ILoggingEvent> log = new ListAppender<>();
	private String email;

	@BeforeEach
	void requireTestDatabase() {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("skillbridge_test");
		email = UUID.randomUUID() + "@example.test";
		log.start();
		root.addAppender(log);
	}

	@AfterEach
	void removeTestStudent() {
		root.detachAppender(log);
		log.stop();
		if (email == null) {
			return;
		}
		jdbc.update("DELETE FROM profiles WHERE student_id IN (SELECT student_id FROM accounts WHERE email_key = ?)",
				email);
		jdbc.update("DELETE FROM accounts WHERE email_key = ?", email);
	}

	@Test
	void commitsAnAccountAndOneEmptyProfileWithTheSameId() {
		long id = registration.register("  " + email.toUpperCase(Locale.ROOT) + "  ", SAMPLE);

		assertThat(id).isPositive();
		assertThat(studentId()).isEqualTo(id);
		assertThat(jdbc.queryForObject("""
				SELECT COUNT(*) FROM profiles
				WHERE student_id = ? AND education IS NULL AND profile_rev = 0 AND skill_rev = 0
				""", Integer.class, id)).isOne();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM profile_skills WHERE student_id = ?",
				Integer.class, id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM study_goals WHERE student_id = ?",
				Integer.class, id)).isZero();

		String encoded = storedHash();
		assertTrue(encoded.startsWith("$argon2id$"));
		assertTrue(encoder.matches(SAMPLE, encoded));
		assertFalse(encoder.matches(SAMPLE.strip(), encoded));
	}

	@Test
	void duplicateKeepsTheOriginalCredentialsAndEditedProfile() {
		long id = registration.register(email, SAMPLE);
		String before = storedHash();
		jdbc.update("UPDATE profiles SET education = ?, profile_rev = 1 WHERE student_id = ?",
				"Computer Engineering", id);

		assertThrows(DuplicateEmailException.class,
				() -> registration.register(" " + email.toUpperCase(Locale.ROOT) + " ", OTHER));

		assertThat(studentId()).isEqualTo(id);
		assertTrue(before.equals(storedHash()), "The original password hash changed");
		assertPrivateDuplicateLog();
		assertThat(jdbc.queryForObject("SELECT education FROM profiles WHERE student_id = ? AND profile_rev = 1",
				String.class, id)).isEqualTo("Computer Engineering");
	}

	@Test
	void invalidPasswordLeavesNoAccount() {
		assertThrows(IllegalArgumentException.class, () -> registration.register(email, "too short"));
		assertThat(accountCount()).isZero();
	}

	@Test
	void failedProfileInsertRollsBackTheFlushedAccount(@Autowired AccountRepository accounts,
			@Autowired PlatformTransactionManager manager) {
		// Replace only the profile writer. MySQL rejects the invalid revision pair.
		ProfileService failingProfiles = mock(ProfileService.class);
		doAnswer(call -> {
			Account account = call.getArgument(0);
			assertThat(studentId()).isEqualTo(account.getStudentId());
			jdbc.update("INSERT INTO profiles (student_id, profile_rev, skill_rev) VALUES (?, 0, 1)",
					account.getStudentId());
			return null;
		}).when(failingProfiles).createEmptyProfile(any(Account.class));

		var service = new StudentRegistrationService(accounts, failingProfiles, encoder, manager);
		var failure = assertThrows(DataAccessException.class, () -> service.register(email, SAMPLE));

		assertThat(failure.getMostSpecificCause()).isInstanceOfSatisfying(SQLException.class, sql -> {
			assertThat(sql.getErrorCode()).isEqualTo(3819);
			assertThat(sql.getMessage()).contains("ck_profiles_revs");
		});
		assertThat(accountCount()).isZero();
	}

	@Test
	void concurrentRegistrationsProduceOneAccountAndOneProfile() throws Exception {
		var start = new CyclicBarrier(2);
		try (var pool = Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> tryRegister(start, email, SAMPLE));
			var second = pool.submit(() -> tryRegister(start, email.toUpperCase(Locale.ROOT), OTHER));
			boolean firstWon = first.get(30, TimeUnit.SECONDS);
			boolean secondWon = second.get(30, TimeUnit.SECONDS);
			assertThat(firstWon).isNotEqualTo(secondWon);
			assertThat(accountCount()).isOne();
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM profiles WHERE student_id = ?",
					Integer.class, studentId())).isOne();
			assertTrue(encoder.matches(firstWon ? SAMPLE : OTHER, storedHash()));
			assertPrivateDuplicateLog();
		}
	}

	private void assertPrivateDuplicateLog() {
		boolean sawCode = false;
		for (ILoggingEvent event : log.list) {
			String text = event.getFormattedMessage();
			if (event.getThrowableProxy() != null) {
				text += ThrowableProxyUtil.asString(event.getThrowableProxy());
			}
			// A failed assertion must not echo the sensitive log record into the test report.
			assertFalse(text.toLowerCase(Locale.ROOT).contains(email), "Email in registration log");
			assertFalse(text.contains(SAMPLE.strip()) || text.contains(OTHER) || text.contains("$argon2id$"),
					"Credential in registration log");
			sawCode |= text.contains("1062") && text.contains("23000");
		}
		assertTrue(sawCode, "Expected the duplicate error code and SQL state to remain visible");
	}

	private boolean tryRegister(CyclicBarrier start, String input, String password) throws Exception {
		start.await(10, TimeUnit.SECONDS);
		try {
			registration.register(input, password);
			return true;
		} catch (DuplicateEmailException expected) {
			return false;
		}
	}

	private int accountCount() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM accounts WHERE email_key = ?", Integer.class, email);
	}

	private long studentId() {
		return jdbc.queryForObject("SELECT student_id FROM accounts WHERE email_key = ?", Long.class, email);
	}

	private String storedHash() {
		return jdbc.queryForObject("SELECT password_hash FROM accounts WHERE email_key = ?", String.class, email);
	}
}
