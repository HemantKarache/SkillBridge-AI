package io.github.hemantkarache.skillbridge.planning;

final class StudyPlanException extends RuntimeException {

	enum Code {
		INVALID_REQUEST, ACCOUNT_NOT_FOUND, GOAL_REQUIRED, JOB_REVIEW_REQUIRED, PLAN_CONFLICT, TASK_NOT_FOUND
	}

	private final Code code;

	StudyPlanException(Code code) {
		super(code.name());
		this.code = code;
	}

	Code code() {
		return code;
	}
}
