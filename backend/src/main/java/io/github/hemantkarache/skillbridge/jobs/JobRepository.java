package io.github.hemantkarache.skillbridge.jobs;

import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JobRepository {

	record Saved(String description, long jobRev, Map<String, JobUpdate.Skill> skills) {
		JobView view() {
			return JobView.from(description, skills, jobRev);
		}
	}

	private final JdbcTemplate jdbc;

	JobRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// Read the potentially large posting only once. The service supplies the transaction snapshot.
	Saved find(long studentId) {
		record Header(String description, long revision) {}
		var rows = jdbc.query("SELECT description, job_rev FROM target_jobs WHERE student_id = ?",
				(row, index) -> new Header(row.getString(1), row.getLong(2)), studentId);
		if (rows.isEmpty()) {
			return null;
		}
		Header job = rows.getFirst();
		return new Saved(job.description(), job.revision(), skills(studentId));
	}

	private Map<String, JobUpdate.Skill> skills(long studentId) {
		Map<String, JobUpdate.Skill> skills = new HashMap<>();
		jdbc.query("SELECT skill_key, entered_name, importance FROM job_skills WHERE student_id = ?",
				row -> {
					skills.put(row.getString(1), new JobUpdate.Skill(row.getString(2), row.getString(3)));
				}, studentId);
		return Map.copyOf(skills);
	}

	void replace(long studentId, JobUpdate job, long revision) {
		if (job.jobRev() == 0) {
			jdbc.update("""
					INSERT INTO target_jobs (student_id, description, job_rev, confirmed_at)
					VALUES (?, ?, ?, UTC_TIMESTAMP(6))
					""", studentId, job.description(), revision);
		} else {
			jdbc.update("""
					UPDATE target_jobs SET description = ?, job_rev = ?, confirmed_at = UTC_TIMESTAMP(6)
					WHERE student_id = ?
					""", job.description(), revision, studentId);
			jdbc.update("DELETE FROM job_skills WHERE student_id = ?", studentId);
		}
		jdbc.batchUpdate("""
				INSERT INTO job_skills (student_id, skill_key, entered_name, importance)
				VALUES (?, ?, ?, ?)
				""", job.skills().entrySet().stream()
						.map(entry -> new Object[] { studentId, entry.getKey(),
								entry.getValue().name(), entry.getValue().importance() })
						.toList());
	}
}
