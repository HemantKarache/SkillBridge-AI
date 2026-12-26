package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import io.github.hemantkarache.skillbridge.identity.Account;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StudyGoalTest {

	// The same instant is 31 May in UTC and midnight on 1 June in Kolkata.
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-05-31T18:30:00Z"), ZoneOffset.UTC);
	private static final LocalDate TODAY = LocalDate.of(2027, 6, 1);
	private static final String ZONE = "Asia/Kolkata";
	private final Account account = new Account("goal@example.test", "test-only-hash");

	@Test
	void acceptsTheStudentsLocalTodayAndStartsAtRevisionOne() {
		StudyGoal goal = StudyGoal.create(account, "  Java Developer  ", TODAY, 120, ZONE, CLOCK);
		assertThat(goal.getTargetRole()).isEqualTo("Java Developer");
		assertThat(goal.getDeadline()).isEqualTo(TODAY);
		assertThat(goal.getDailyMinutes()).isEqualTo(120);
		assertThat(goal.getTimeZone()).isEqualTo(ZONE);
		assertThat(goal.getGoalRev()).isEqualTo(1L);
	}

	@Test
	void checksTheDeadlineInTheProposedZoneEvenWhenOnlyTheZoneChanges() {
		LocalDate may31 = TODAY.minusDays(1);
		StudyGoal goal = StudyGoal.create(account, "Developer", may31, 60, "UTC", CLOCK);

		assertThrows(IllegalArgumentException.class,
				() -> goal.revise("Developer", may31, 60, ZONE, CLOCK));
		assertThat(goal.getTimeZone()).isEqualTo("UTC");
		assertThat(goal.getGoalRev()).isEqualTo(1L);
	}

	@Test
	void rejectsMissingAccount() {
		assertThrows(IllegalArgumentException.class,
				() -> StudyGoal.create(null, "Developer", TODAY, 60, ZONE, CLOCK));
	}

	@Test
	void rejectsMissingAndBlankRoles() {
		assertThrows(IllegalArgumentException.class, () -> create(null, 60));
		assertThrows(IllegalArgumentException.class, () -> create(" \t\n\u00a0", 60));
	}

	@Test
	void countsUnicodeCodePointsWhenCheckingRoleLength() {
		String limit = "a".repeat(159) + "\uD83D\uDCBB";
		assertThat(create(limit, 60).getTargetRole()).isEqualTo(limit);
		assertThrows(IllegalArgumentException.class, () -> create(limit + "b", 60));
	}

	@Test
	void rejectsMissingPastAndUnstorableDeadlines() {
		assertThrows(IllegalArgumentException.class,
				() -> StudyGoal.create(account, "Developer", null, 60, ZONE, CLOCK));
		assertThrows(IllegalArgumentException.class,
				() -> StudyGoal.create(account, "Developer", TODAY.minusDays(1), 60, ZONE, CLOCK));
		assertThrows(IllegalArgumentException.class,
				() -> StudyGoal.create(account, "Developer", LocalDate.MAX, 60, ZONE, CLOCK));
	}

	@Test
	void rejectsMissingAndUnknownTimeZones() {
		assertThrows(IllegalArgumentException.class,
				() -> StudyGoal.create(account, "Developer", TODAY, 60, null, CLOCK));
		assertThrows(IllegalArgumentException.class,
				() -> StudyGoal.create(account, "Developer", TODAY, 60, "Invalid/Zone", CLOCK));
	}

	@ParameterizedTest
	@ValueSource(ints = { 1, 1440 })
	void acceptsBothDailyLimits(int minutes) {
		assertThat(create("Developer", minutes).getDailyMinutes()).isEqualTo(minutes);
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 1441, 65537 })
	void rejectsInvalidMinutesBeforeConversionToShort(int minutes) {
		assertThrows(IllegalArgumentException.class, () -> create("Developer", minutes));
	}

	@Test
	void ignoresAnUnchangedProposalAfterTrimming() {
		StudyGoal goal = create("Developer", 60);
		goal.revise("  Developer ", TODAY, 60, ZONE, CLOCK);
		assertThat(goal.getGoalRev()).isEqualTo(1L);
	}

	@Test
	void changingSeveralFieldsAtOnceAdvancesOnlyOneRevision() {
		StudyGoal goal = create("Developer", 60);
		goal.revise("Analyst", TODAY.plusDays(5), 90, "UTC", CLOCK);
		assertThat(goal.getGoalRev()).isEqualTo(2L);
		assertThat(goal.getTargetRole()).isEqualTo("Analyst");
		assertThat(goal.getDeadline()).isEqualTo(TODAY.plusDays(5));
		assertThat(goal.getDailyMinutes()).isEqualTo(90);
		assertThat(goal.getTimeZone()).isEqualTo("UTC");
	}

	@Test
	void failedEditLeavesEveryFieldUntouched() {
		StudyGoal goal = create("Developer", 60);
		assertThrows(IllegalArgumentException.class,
				() -> goal.revise("Analyst", TODAY.plusDays(5), 0, "UTC", CLOCK));
		assertThat(goal.getTargetRole()).isEqualTo("Developer");
		assertThat(goal.getDeadline()).isEqualTo(TODAY);
		assertThat(goal.getDailyMinutes()).isEqualTo(60);
		assertThat(goal.getTimeZone()).isEqualTo(ZONE);
		assertThat(goal.getGoalRev()).isEqualTo(1L);
	}

	private StudyGoal create(String role, int minutes) {
		return StudyGoal.create(account, role, TODAY, minutes, ZONE, CLOCK);
	}
}
