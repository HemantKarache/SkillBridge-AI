package io.github.hemantkarache.skillbridge.identity;

import java.io.Serial;
import java.util.List;

import org.springframework.security.core.userdetails.User;

/** A fresh security identity per lookup. ProviderManager erases its hash after verification. */
public final class StudentPrincipal extends User {

	@Serial
	private static final long serialVersionUID = 1L;

	private final long studentId;

	StudentPrincipal(long studentId, String emailKey, String passwordHash) {
		super(emailKey, passwordHash, List.of());
		this.studentId = studentId;
	}

	public long studentId() {
		return studentId;
	}

	@Override
	public String toString() {
		return "StudentPrincipal[redacted]";
	}
}
