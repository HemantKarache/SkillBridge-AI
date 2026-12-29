package io.github.hemantkarache.skillbridge.jobs;

import java.util.List;

import io.github.hemantkarache.skillbridge.identity.StudentAccountLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobService {

	private final StudentAccountLock accounts;
	private final JobRepository jobs;

	JobService(StudentAccountLock accounts, JobRepository jobs) {
		this.accounts = accounts;
		this.jobs = jobs;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public JobView read(long studentId) {
		var saved = jobs.find(studentId);
		return saved == null ? JobView.empty() : saved.view();
	}

	public record Requirement(String name, boolean required) {
	}

	// Comparison needs only confirmed rows, without the posting or its highlight offsets.
	@Transactional(readOnly = true)
	public List<Requirement> requirements(long studentId) {
		return jobs.skills(studentId).values().stream()
				.map(skill -> new Requirement(skill.name(), "REQUIRED".equals(skill.importance())))
				.toList();
	}

	@Transactional
	public JobView confirm(long studentId, JobUpdate job) {
		// Serialize even two first confirmations, when there is no target_jobs row to lock.
		if (!accounts.lock(studentId)) {
			throw new JobException(JobException.Code.ACCOUNT_NOT_FOUND);
		}
		var saved = jobs.find(studentId);
		long revision = saved == null ? 0 : saved.jobRev();
		if (revision != job.jobRev()) {
			throw new JobException(JobException.Code.JOB_CONFLICT);
		}
		if (saved != null && saved.description().equals(job.description()) && saved.skills().equals(job.skills())) {
			return saved.view();
		}
		long next = Math.incrementExact(revision);
		jobs.replace(studentId, job, next);
		return JobView.from(job.description(), job.skills(), next);
	}
}
