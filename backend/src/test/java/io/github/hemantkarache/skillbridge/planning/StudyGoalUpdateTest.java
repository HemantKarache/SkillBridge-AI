package io.github.hemantkarache.skillbridge.planning;

import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.hemantkarache.skillbridge.identity.Account;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StudyGoalUpdateTest {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-05-31T18:30:00Z"), ZoneOffset.UTC);
	private final Account student = new Account("goal@example.test", "test-only-hash");
	private final Map<String, Object> fields = new HashMap<>(Map.of(
			"targetRole", " Java Developer ", "deadline", "2027-06-01", "dailyMinutes", 120,
			"timeZone", "Asia/Kolkata", "goalRev", 0));

	@Test
	void acceptsLocalTodayAndReturnsTheNormalisedGoal() {
		assertThat(create()).isEqualTo(new StudyGoalView("Java Developer", "2027-06-01", 120, "Asia/Kolkata", 1));
	}

	@Test
	void requiresAllFiveKeysAndRejectsExtraKeys() {
		for (String key : List.copyOf(fields.keySet())) {
			Object original = fields.remove(key);
			rejected(StudyGoalException.Code.INVALID_REQUEST);
			fields.put(key, original);
		}
		fields.put("studentId", 78);
		rejected(StudyGoalException.Code.INVALID_REQUEST);
	}

	@Test
	void requiresANonNegativeIntegralRevisionWithoutOverflow() {
		for (Object value : List.of(-1, -2L, "0", 1.0, false, BigInteger.ONE.shiftLeft(63))) {
			fields.put("goalRev", value);
			rejected(StudyGoalException.Code.INVALID_REVISION);
		}
		fields.put("goalRev", null);
		rejected(StudyGoalException.Code.INVALID_REVISION);
		fields.put("goalRev", Long.MAX_VALUE);
		assertThat(StudyGoalUpdate.from(fields).goalRev()).isEqualTo(Long.MAX_VALUE);
	}

	@Test
	void rejectsFractionsStringsAndBudgetsThatWouldWrapToAValidNumber() {
		for (Object value : List.of(1.5, "120", true, 65537, 4294967297L, BigInteger.ONE.shiftLeft(80))) {
			fields.put("dailyMinutes", value);
			invalid("dailyMinutes");
		}
		fields.put("dailyMinutes", 1440L);
		assertThat(create().dailyMinutes()).isEqualTo(1440);
	}

	@Test
	void acceptsOnlyRealCalendarDatesWithFourDigitYears() {
		for (Object value : List.of("2027-6-01", "2027-02-29", "2027-06-01T12:30:00Z",
				"+10000-04-01", "2027-06-01 ", 20270601)) {
			fields.put("deadline", value);
			invalid("deadline");
		}
		fields.put("deadline", "2028-02-29");
		assertThat(create().deadline()).isEqualTo("2028-02-29");
	}

	@Test
	void reportsPastDeadlineAndBadBudgetTogether() {
		fields.put("deadline", "2027-05-31");
		fields.put("dailyMinutes", 0);
		invalid("deadline", "dailyMinutes");
		fields.put("timeZone", "UTC");
		invalid("dailyMinutes");
	}

	@Test
	void reportsEveryInvalidTypeWithoutEchoingPrivateInput() {
		fields.put("targetRole", Map.of("name", "Developer"));
		fields.put("timeZone", false);
		fields.put("deadline", null);
		fields.put("dailyMinutes", null);
		invalid("targetRole", "timeZone", "deadline", "dailyMinutes");
	}

	@Test
	void rejectsMultilineAndMalformedRoleText() {
		for (String role : List.of("Dev\nOps", "Dev\u2028Ops", "SDE\uD800", "A\u0000B")) {
			fields.put("targetRole", role);
			invalid("targetRole");
		}
	}

	@Test
	void neverGuessesTheLocalDateForAnUnknownZone() {
		fields.put("timeZone", "Unknown/Zone");
		fields.put("deadline", "2027-05-31");
		invalid("timeZone");
	}

	@Test
	void anInvalidProposalCannotPartiallyChangeAnExistingGoal() {
		StudyGoal goal = StudyGoal.create(student, "Developer", LocalDate.of(2027, 6, 3), 60, "UTC", CLOCK);
		StudyGoalView original = StudyGoalView.from(goal);
		InvalidStudyGoal failure = assertThrows(InvalidStudyGoal.class,
				() -> goal.revise("Analyst", LocalDate.of(2027, 5, 31), -4, "Asia/Kolkata", CLOCK));
		assertThat(failure.fields()).containsExactly("deadline", "dailyMinutes");
		assertThat(StudyGoalView.from(goal)).isEqualTo(original);
	}

	@Test
	void requestAndResponseToStringHideGoalDetails() {
		assertThat(StudyGoalUpdate.from(fields).toString()).doesNotContain("Developer", "Kolkata", "2027");
		assertThat(create().toString()).doesNotContain("Developer", "Kolkata", "2027");
	}

	private StudyGoalView create() {
		StudyGoalUpdate update = StudyGoalUpdate.from(fields);
		return StudyGoalView.from(StudyGoal.create(student, update.targetRole(), update.deadline(),
				update.dailyMinutes(), update.timeZone(), CLOCK));
	}

	private void invalid(String... names) {
		InvalidStudyGoal failure = assertThrows(InvalidStudyGoal.class, this::create);
		assertThat(failure.fields()).containsExactly(names);
	}

	private void rejected(StudyGoalException.Code expected) {
		StudyGoalException failure = assertThrows(StudyGoalException.class, () -> StudyGoalUpdate.from(fields));
		assertThat(failure.code()).isEqualTo(expected);
	}
}
