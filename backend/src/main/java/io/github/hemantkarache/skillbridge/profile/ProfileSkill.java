package io.github.hemantkarache.skillbridge.profile;

import io.github.hemantkarache.skillbridge.catalogue.SkillName;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "profile_skills")
public class ProfileSkill implements Persistable<ProfileSkillId> {

	@EmbeddedId
	private ProfileSkillId id;

	@MapsId("studentId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Profile profile;

	@Column(name = "entered_name", nullable = false, length = 160)
	private String enteredName;

	// The ID exists before insertion. A new skill must never silently merge into an existing row.
	@Transient
	private boolean newSkill = true;

	protected ProfileSkill() {
		// Required by JPA.
	}

	public ProfileSkill(Profile profile, String input) {
		if (profile == null) {
			throw new IllegalArgumentException("Profile is required");
		}
		SkillName name = new SkillName(input);
		this.id = new ProfileSkillId(profile.getStudentId(), name);
		this.profile = profile;
		this.enteredName = name.getEnteredName();
	}

	@Override
	public ProfileSkillId getId() {
		return id;
	}

	public String getEnteredName() {
		return enteredName;
	}

	@Override
	public boolean isNew() {
		return newSkill;
	}

	@PostPersist
	@PostLoad
	private void markPersisted() {
		newSkill = false;
	}
}
