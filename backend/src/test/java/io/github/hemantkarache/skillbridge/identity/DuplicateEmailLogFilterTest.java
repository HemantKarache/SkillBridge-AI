package io.github.hemantkarache.skillbridge.identity;

import java.sql.SQLException;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import org.junit.jupiter.api.Test;

import static ch.qos.logback.core.spi.FilterReply.DENY;
import static ch.qos.logback.core.spi.FilterReply.NEUTRAL;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DuplicateEmailLogFilterTest {

	private static final String DETAIL = "Duplicate entry 'student@example.test' for key 'accounts.uq_account_email'";
	private final DuplicateEmailLogFilter filter = new DuplicateEmailLogFilter();
	private final LoggerContext context = new LoggerContext();
	private final Logger jdbc = context.getLogger("org.hibernate.orm.jdbc.error");

	@Test
	void dropsEmailDetailsForBothDriverKeyFormats() {
		assertEquals(DENY, filter.decide(null, jdbc, Level.WARN, DETAIL, null, null));
		String shortKey = "Duplicate entry '{}' for key '{}'";
		Object[] values = { "o'neil+class@example.test", "uq_account_email" };
		assertEquals(DENY, filter.decide(null, jdbc, Level.WARN, shortKey, values, null));
	}

	@Test
	void dropsTheDebugStackTraceWithTheDuplicateEmail() {
		var duplicate = new SQLException(DETAIL, "23000", 1062);
		assertEquals(DENY, filter.decide(null, jdbc, Level.DEBUG, "could not execute statement", null, duplicate));
	}

	@Test
	void keepsErrorCodesAndUnrelatedDatabaseFailures() {
		String codes = "HHH000247: ErrorCode: 1062, SQLState: 23000";
		assertEquals(NEUTRAL, filter.decide(null, jdbc, Level.WARN, codes, null, null));
		String other = "Duplicate entry '42' for key 'profiles.PRIMARY'";
		assertEquals(NEUTRAL, filter.decide(null, jdbc, Level.WARN, other, null, null));
		var failure = new SQLException("Check constraint 'ck_profiles_revs' is violated", "HY000", 3819);
		assertEquals(NEUTRAL, filter.decide(null, jdbc, Level.DEBUG, "insert failed", null, failure));
	}

	@Test
	void leavesOtherLoggersAndLevelChecksAlone() {
		Logger other = context.getLogger("other.logger");
		assertEquals(NEUTRAL, filter.decide(null, other, Level.WARN, DETAIL, null, null));
		assertEquals(NEUTRAL, filter.decide(null, jdbc, Level.WARN, null, null, null));
	}
}
