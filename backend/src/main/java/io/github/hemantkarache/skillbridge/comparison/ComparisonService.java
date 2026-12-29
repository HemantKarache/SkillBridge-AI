package io.github.hemantkarache.skillbridge.comparison;

import io.github.hemantkarache.skillbridge.jobs.JobService;
import io.github.hemantkarache.skillbridge.profile.ProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComparisonService {

	private final ProfileService profiles;
	private final JobService jobs;

	ComparisonService(ProfileService profiles, JobService jobs) {
		this.profiles = profiles;
		this.jobs = jobs;
	}

	// Both reads share one MySQL snapshot even when another tab saves between them.
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public SkillGap compare(long studentId) {
		return SkillMatcher.compare(profiles.skillNames(studentId), jobs.requirements(studentId));
	}
}
