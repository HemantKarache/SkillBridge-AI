package io.github.hemantkarache.skillbridge.identity;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinate writes for one student without loading credentials into other modules. */
@Component
public class StudentAccountLock {

	private final JdbcTemplate jdbc;

	public StudentAccountLock(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// Call before reading any versioned data. The caller's transaction holds the lock.
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean lock(long studentId) {
		return !jdbc.queryForList("SELECT student_id FROM accounts WHERE student_id = ? FOR UPDATE",
				Long.class, studentId).isEmpty();
	}
}
