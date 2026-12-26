package io.github.hemantkarache.skillbridge.identity;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "accounts")
public class Account {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "student_id", nullable = false, updatable = false)
	private Long studentId;

	@Column(name = "email_key", nullable = false, unique = true, length = 254)
	private String emailKey;

	@Column(name = "password_hash", nullable = false, length = 255)
	private String passwordHash;

	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	protected Account() {
		// JPA uses this constructor when loading an existing account.
	}

	/** The caller must encode the password before creating an account. */
	public Account(String email, String passwordHash) {
		this.emailKey = normalizeEmail(email);
		if (passwordHash == null || passwordHash.isBlank() || passwordHash.length() > 255) {
			throw new IllegalArgumentException("Invalid password hash");
		}
		this.passwordHash = passwordHash;
		// The V1 schema stores UTC timestamps with microsecond precision.
		this.createdAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
	}

	static String normalizeEmail(String email) {
		if (email == null || email.isBlank()) {
			throw new IllegalArgumentException("Email is required");
		}
		String key = email.strip().toLowerCase(Locale.ROOT);
		if (key.codePointCount(0, key.length()) > 254) {
			throw new IllegalArgumentException("Email exceeds 254 characters");
		}
		return key;
	}

	// Package access keeps the encoded password out of the public entity API.
	String passwordHashForAuthentication() {
		return passwordHash;
	}

	public Long getStudentId() {
		return studentId;
	}

	public String getEmailKey() {
		return emailKey;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}
}
