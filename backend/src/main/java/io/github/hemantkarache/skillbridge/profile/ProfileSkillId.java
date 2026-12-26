package io.github.hemantkarache.skillbridge.profile;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

import io.github.hemantkarache.skillbridge.catalogue.SkillName;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class ProfileSkillId implements Serializable {

	@Serial
	private static final long serialVersionUID = 1L;

	@Column(name = "student_id", nullable = false)
	private Long studentId;

	@Column(name = "skill_key", nullable = false, length = 200)
	private String skillKey;

	protected ProfileSkillId() {
		// Required by JPA.
	}

	ProfileSkillId(Long studentId, SkillName name) {
		if (studentId == null) {
			throw new IllegalArgumentException("A saved profile is required");
		}
		this.studentId = studentId;
		this.skillKey = name.getKey();
	}

	/** Use the same name rules for repository lookups and new rows. */
	public static ProfileSkillId forName(Long studentId, String input) {
		return new ProfileSkillId(studentId, new SkillName(input));
	}

	public Long getStudentId() {
		return studentId;
	}

	public String getSkillKey() {
		return skillKey;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof ProfileSkillId that
				&& Objects.equals(studentId, that.studentId)
				&& Objects.equals(skillKey, that.skillKey);
	}

	@Override
	public int hashCode() {
		return Objects.hash(studentId, skillKey);
	}
}
