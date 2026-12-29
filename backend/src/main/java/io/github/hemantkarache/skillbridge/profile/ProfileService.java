package io.github.hemantkarache.skillbridge.profile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.hemantkarache.skillbridge.catalogue.SkillName;
import io.github.hemantkarache.skillbridge.identity.Account;
import io.github.hemantkarache.skillbridge.identity.StudentAccountLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.PROFILE_CONFLICT;
import static io.github.hemantkarache.skillbridge.profile.ProfileException.Code.PROFILE_NOT_FOUND;

@Service
public class ProfileService {

	private final ProfileRepository profiles;
	private final ProfileSkillRepository skills;
	private final StudentAccountLock accounts;

	public ProfileService(ProfileRepository profiles, ProfileSkillRepository skills, StudentAccountLock accounts) {
		this.profiles = profiles;
		this.skills = skills;
		this.accounts = accounts;
	}

	// Only create the initial profile as part of an existing transaction.
	@Transactional(propagation = Propagation.MANDATORY)
	public void createEmptyProfile(Account account) {
		profiles.save(new Profile(account));
	}

	// Read the summary and the skill rows from a single MySQL snapshot.
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public ProfileView read(long studentId) {
		return view(requireProfile(studentId), skills.findAllByStudentId(studentId));
	}

	@Transactional(readOnly = true)
	public List<String> skillNames(long studentId) {
		return skills.findAllByStudentId(studentId).stream().map(ProfileSkill::getEnteredName).toList();
	}

	@Transactional
	public ProfileView update(long studentId, ProfileUpdate update) {
		// Take the shared account lock before reading the revision, even for a possible no-op.
		if (!accounts.lock(studentId)) {
			throw new ProfileException(PROFILE_NOT_FOUND);
		}
		Profile profile = requireProfile(studentId);
		if (profile.getProfileRev() != update.profileRev()) {
			throw new ProfileException(PROFILE_CONFLICT);
		}

		List<ProfileSkill> current = skills.findAllByStudentId(studentId);
		Map<String, SkillName> additions = new HashMap<>(update.skills());
		boolean keysChanged = false;
		boolean spellingChanged = false;
		for (ProfileSkill row : current) {
			SkillName retained = additions.remove(row.getId().getSkillKey());
			if (retained == null) {
				skills.delete(row);
				keysChanged = true;
			} else if (row.updateSpelling(retained)) {
				spellingChanged = true;
			}
		}
		for (SkillName added : additions.values()) {
			skills.save(new ProfileSkill(profile, added));
			keysChanged = true;
		}
		profile.applyChanges(update.education(), keysChanged, spellingChanged);
		// The repository orders by canonical key. Re-read only when membership changed.
		return view(profile, keysChanged ? skills.findAllByStudentId(studentId) : current);
	}

	private Profile requireProfile(long studentId) {
		return profiles.findById(studentId).orElseThrow(() -> new ProfileException(PROFILE_NOT_FOUND));
	}

	private static ProfileView view(Profile profile, List<ProfileSkill> rows) {
		List<String> names = rows.stream().map(ProfileSkill::getEnteredName).toList();
		return new ProfileView(profile.getEducation(), names, profile.getProfileRev(), profile.getSkillRev());
	}
}
