package io.github.hemantkarache.skillbridge.planning;

final class StudyGoalException extends RuntimeException {

	enum Code {
		INVALID_REQUEST, INVALID_REVISION, ACCOUNT_NOT_FOUND, GOAL_CONFLICT
	}

	private final Code code;

	StudyGoalException(Code code) {
		super(code.name());
		this.code = code;
	}

	Code code() {
		return code;
	}
}
