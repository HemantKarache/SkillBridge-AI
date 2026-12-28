package io.github.hemantkarache.skillbridge.jobs;

final class JobException extends RuntimeException {

	enum Code {
		INVALID_REQUEST, INVALID_REVISION, INVALID_DESCRIPTION, INVALID_REQUIREMENTS,
		CONFLICTING_IMPORTANCE, JOB_CONFLICT, ACCOUNT_NOT_FOUND
	}

	private final Code code;

	JobException(Code code) {
		super(code.name());
		this.code = code;
	}

	Code code() {
		return code;
	}
}
