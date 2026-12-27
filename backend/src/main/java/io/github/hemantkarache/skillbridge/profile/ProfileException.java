package io.github.hemantkarache.skillbridge.profile;

final class ProfileException extends RuntimeException {

	enum Code {
		INVALID_REQUEST, INVALID_REVISION, INVALID_EDUCATION, INVALID_SKILLS,
		PROFILE_NOT_FOUND, PROFILE_CONFLICT
	}

	private final Code code;

	ProfileException(Code code) {
		super(code.name());
		this.code = code;
	}

	Code code() {
		return code;
	}
}
