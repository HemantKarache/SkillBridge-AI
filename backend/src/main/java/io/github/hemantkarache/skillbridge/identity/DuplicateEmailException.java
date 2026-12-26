package io.github.hemantkarache.skillbridge.identity;

public class DuplicateEmailException extends RuntimeException {

	DuplicateEmailException() {
		super("Email address already registered");
	}
}
