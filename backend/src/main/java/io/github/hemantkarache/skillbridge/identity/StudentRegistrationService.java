package io.github.hemantkarache.skillbridge.identity;

import java.sql.SQLException;

import io.github.hemantkarache.skillbridge.profile.ProfileService;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class StudentRegistrationService {

	private final AccountRepository accounts;
	private final ProfileService profiles;
	private final PasswordEncoder encoder;
	private final TransactionTemplate transaction;

	public StudentRegistrationService(AccountRepository accounts, ProfileService profiles,
			PasswordEncoder encoder, PlatformTransactionManager manager) {
		this.accounts = accounts;
		this.profiles = profiles;
		this.encoder = encoder;
		this.transaction = new TransactionTemplate(manager);
	}

	/** Register a student and return the generated student ID. */
	public long register(String email, String password) {
		String key = RegistrationRules.emailKey(email);
		RegistrationRules.validatePassword(password);

		// Finish the expensive hash before opening the registration transaction.
		Account account = new Account(key, encoder.encode(password));
		return transaction.execute(status -> {
			Account saved = insertAccount(account);
			profiles.createEmptyProfile(saved);
			return saved.getStudentId();
		});
	}

	private Account insertAccount(Account account) {
		// MySQL arbitrates concurrent registrations through the unique email key.
		try {
			return accounts.saveAndFlush(account);
		} catch (DataIntegrityViolationException failure) {
			if (isDuplicateEmail(failure)) {
				throw new DuplicateEmailException();
			}
			throw failure;
		}
	}

	private static boolean isDuplicateEmail(DataIntegrityViolationException failure) {
		if (!(failure.getMostSpecificCause() instanceof SQLException sql) || sql.getErrorCode() != 1062) {
			return false;
		}
		// Prefer the constraint name when Hibernate can extract it.
		if (failure.getCause() instanceof ConstraintViolationException violation) {
			String key = violation.getConstraintName();
			if (key != null) {
				return "uq_account_email".equals(key) || "accounts.uq_account_email".equals(key);
			}
		}
		// Connector/J can also report the key only in the MySQL error text.
		String message = sql.getMessage();
		return message != null && (message.endsWith("'accounts.uq_account_email'")
				|| message.endsWith("'uq_account_email'"));
	}
}
