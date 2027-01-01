package io.github.hemantkarache.skillbridge.planning;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.hemantkarache.skillbridge.catalogue.ExerciseReleases;
import io.github.hemantkarache.skillbridge.catalogue.SkillName;
import io.github.hemantkarache.skillbridge.planning.ExerciseSelector.Task;
import io.github.hemantkarache.skillbridge.planning.SavedStudyPlan.Entry;
import io.github.hemantkarache.skillbridge.planning.SavedStudyPlan.Sources;
import io.github.hemantkarache.skillbridge.planning.StudyPlanScheduler.Completion;
import io.github.hemantkarache.skillbridge.planning.StudySchedule.HoldReason;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class StudyPlanRepository {

	private final JdbcTemplate jdbc;

	StudyPlanRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	boolean exists(long studentId) {
		return !jdbc.queryForList("SELECT student_id FROM study_plans WHERE student_id = ?",
				Long.class, studentId).isEmpty();
	}

	Sources sources(long studentId, String catalogueRevision) {
		return jdbc.query("""
				SELECT p.skill_rev, g.goal_rev, j.job_rev FROM profiles p
				LEFT JOIN study_goals g ON g.student_id = p.student_id
				LEFT JOIN target_jobs j ON j.student_id = p.student_id
				WHERE p.student_id = ?
				""", (row, index) -> new Sources(row.getLong(1), row.getLong(2), row.getLong(3),
						catalogueRevision), studentId)
				.stream().findFirst().orElseThrow(() -> new StudyPlanException(StudyPlanException.Code.ACCOUNT_NOT_FOUND));
	}

	Map<String, Completion> history(long studentId) {
		// Include exercises no longer in the plan. Their original estimates still consume today's time.
		var history = new HashMap<String, Completion>();
		jdbc.query("""
				SELECT exercise_key, completed_at, minutes_used, catalogue_rev
				FROM exercise_completions WHERE student_id = ?
				""", row -> {
					var time = row.getObject(2, LocalDateTime.class).toInstant(ZoneOffset.UTC);
					history.put(row.getString(1), new Completion(time, row.getInt(3), row.getString(4)));
				}, studentId);
		return Map.copyOf(history);
	}

	Optional<SavedStudyPlan> find(long studentId, Sources current, Map<String, Completion> history) {
		record Header(long revision, long progress, Sources sources, Instant approvedAt) {}
		var headers = jdbc.query("""
				SELECT plan_rev, progress_rev, source_skill_rev, source_goal_rev, source_job_rev,
				       catalogue_rev, approved_at FROM study_plans WHERE student_id = ?
				""", (row, index) -> new Header(row.getLong(1), row.getLong(2),
						new Sources(row.getLong(3), row.getLong(4), row.getLong(5), row.getString(6)),
						row.getObject(7, LocalDateTime.class).toInstant(ZoneOffset.UTC)), studentId);
		if (headers.isEmpty()) {
			return Optional.empty();
		}
		var header = headers.getFirst();
		var catalogue = ExerciseReleases.forRevision(header.sources().catalogueRev());
		var byKey = new HashMap<String, Entry>();
		jdbc.query("""
				SELECT exercise_key, why_selected, scheduled_on, day_position, hold_reason
				FROM plan_tasks WHERE student_id = ?
				""", row -> {
					String key = row.getString(1);
					var task = new Task(catalogue.exercise(key), row.getString(2), history.containsKey(key));
					String reason = row.getString(5);
					byKey.put(key, new Entry(task, row.getObject(3, LocalDate.class), row.getObject(4, Integer.class),
							reason == null ? null : HoldReason.valueOf(reason)));
				}, studentId);
		var entries = new ArrayList<Entry>();
		for (var exercise : catalogue.dependencyOrder()) {
			Entry entry = byKey.get(exercise.key());
			if (entry != null) {
				entries.add(entry);
			}
		}
		var gaps = jdbc.queryForList("""
				SELECT label_at_approval FROM plan_gaps WHERE student_id = ? ORDER BY skill_key
				""", String.class, studentId);
		return Optional.of(new SavedStudyPlan(header.revision(), header.progress(), header.sources(),
				header.approvedAt(), entries, gaps, current, history));
	}

	void replace(long studentId, long previousRev, Sources sources, Instant approvedAt, StudySchedule schedule) {
		LocalDateTime utc = LocalDateTime.ofInstant(approvedAt, ZoneOffset.UTC);
		if (previousRev == 0) {
			jdbc.update("""
					INSERT INTO study_plans (student_id, plan_rev, progress_rev, source_skill_rev,
					    source_goal_rev, source_job_rev, catalogue_rev, approved_at)
					VALUES (?, 1, 0, ?, ?, ?, ?, ?)
					""", studentId, sources.skillRev(), sources.goalRev(), sources.jobRev(), sources.catalogueRev(), utc);
		} else {
			// The stable header owns the completion history. Only replace the two current lists.
			jdbc.update("""
					UPDATE study_plans SET plan_rev = ?, source_skill_rev = ?, source_goal_rev = ?,
					    source_job_rev = ?, catalogue_rev = ?, approved_at = ? WHERE student_id = ?
					""", Math.incrementExact(previousRev), sources.skillRev(), sources.goalRev(),
					sources.jobRev(), sources.catalogueRev(), utc, studentId);
			jdbc.update("DELETE FROM plan_tasks WHERE student_id = ?", studentId);
			jdbc.update("DELETE FROM plan_gaps WHERE student_id = ?", studentId);
		}

		var rows = new ArrayList<Object[]>();
		for (var day : schedule.days()) {
			int position = 0;
			for (var task : day.tasks()) {
				rows.add(taskRow(studentId, task, day.date(), ++position, null));
			}
		}
		for (var held : schedule.unscheduled()) {
			rows.add(taskRow(studentId, held.task(), null, null, held.reason().name()));
		}
		for (var done : schedule.completed()) {
			rows.add(taskRow(studentId, done, null, null, null));
		}
		if (!rows.isEmpty()) {
			jdbc.batchUpdate("""
					INSERT INTO plan_tasks (student_id, exercise_key, why_selected, scheduled_on, day_position, hold_reason)
					VALUES (?, ?, ?, ?, ?, ?)
					""", rows);
		}
		List<String> gaps = schedule.selection().gapsWithoutExercises();
		if (!gaps.isEmpty()) {
			jdbc.batchUpdate("""
					INSERT INTO plan_gaps (student_id, skill_key, label_at_approval) VALUES (?, ?, ?)
					""", gaps.stream().map(label -> new Object[] { studentId, new SkillName(label).getKey(), label }).toList());
		}
	}

	private static Object[] taskRow(long studentId, Task task, LocalDate date, Integer position, String reason) {
		return new Object[] { studentId, task.exercise().key(), task.whySelected(), date, position, reason };
	}

	void recordCompletion(long studentId, String key, Completion completion) {
		jdbc.update("""
				INSERT INTO exercise_completions (student_id, exercise_key, catalogue_rev, completed_at, minutes_used)
				VALUES (?, ?, ?, ?, ?)
				""", studentId, key, completion.catalogueRev(),
				LocalDateTime.ofInstant(completion.completedAt(), ZoneOffset.UTC), completion.minutesUsed());
		jdbc.update("""
				UPDATE plan_tasks SET scheduled_on = NULL, day_position = NULL, hold_reason = NULL
				WHERE student_id = ? AND exercise_key = ?
				""", studentId, key);
		jdbc.update("UPDATE study_plans SET progress_rev = progress_rev + 1 WHERE student_id = ?", studentId);
	}
}
