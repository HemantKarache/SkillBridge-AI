package io.github.hemantkarache.skillbridge.profile;

import java.util.Objects;

import io.github.hemantkarache.skillbridge.identity.Account;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "profiles")
public class Profile {

	@Id
	private Long studentId;

	// The account supplies the profile's primary key through the same foreign key.
	@MapsId
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Account account;

	@Column(name = "education", columnDefinition = "TEXT")
	private String education;

	@Column(name = "profile_rev", nullable = false)
	private long profileRev;

	@Column(name = "skill_rev", nullable = false)
	private long skillRev;

	protected Profile() {
		// JPA uses this constructor when loading an existing profile.
	}

	/** An empty profile starts with no education summary and both revisions at zero. */
	public Profile(Account account) {
		if (account == null) {
			throw new IllegalArgumentException("Account is required");
		}
		this.account = account;
	}

	void applyChanges(String summary, boolean keysChanged, boolean spellingChanged) {
		if (keysChanged || spellingChanged || !Objects.equals(education, summary)) {
			education = summary;
			profileRev++;
			if (keysChanged) {
				skillRev++;
			}
		}
	}

	public Long getStudentId() {
		return studentId;
	}

	public String getEducation() {
		return education;
	}

	public long getProfileRev() {
		return profileRev;
	}

	public long getSkillRev() {
		return skillRev;
	}
}
