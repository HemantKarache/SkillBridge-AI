package io.github.hemantkarache.skillbridge.planning;

import java.util.LinkedHashMap;
import java.util.UUID;

import io.github.hemantkarache.skillbridge.planning.StudyPlanService.Approval;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

/** Keep only the inputs for a few open tabs. Browser-supplied slots and revisions are never authoritative. */
@Component
@SessionScope
class PlanPreviews {

	private static final int LIMIT = 8;
	private final LinkedHashMap<String, Approval> proposals = new LinkedHashMap<>();

	synchronized String remember(Approval approval) {
		String id = UUID.randomUUID().toString();
		proposals.put(id, approval);
		if (proposals.size() > LIMIT) {
			proposals.pollFirstEntry();
		}
		return id;
	}

	synchronized Approval find(String id, long owner) {
		Approval proposal = proposals.get(id);
		if (proposal == null || proposal.studentId() != owner) {
			throw new StudyPlanException(StudyPlanException.Code.PLAN_CONFLICT);
		}
		return proposal;
	}
}
