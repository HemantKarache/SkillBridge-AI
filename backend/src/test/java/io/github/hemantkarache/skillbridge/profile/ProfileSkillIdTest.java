package io.github.hemantkarache.skillbridge.profile;

import java.util.HashSet;
import java.util.Set;

import io.github.hemantkarache.skillbridge.identity.Account;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProfileSkillIdTest {

	@Test
	void equivalentNamesForOneStudentHaveTheSameIdentity() {
		ProfileSkillId first = ProfileSkillId.forName(101L, "React.js");
		ProfileSkillId second = ProfileSkillId.forName(101L, " REACT ");

		assertThat(first).isEqualTo(second);
		assertThat(first.hashCode()).isEqualTo(second.hashCode());
	}

	@Test
	void bothPartsOfTheKeyDetermineSetMembership() {
		Set<ProfileSkillId> ids = new HashSet<>();

		assertThat(ids.add(ProfileSkillId.forName(101L, "Java"))).isTrue();
		assertThat(ids.add(ProfileSkillId.forName(101L, " JAVA "))).isFalse();
		assertThat(ids.add(ProfileSkillId.forName(101L, "JavaScript"))).isTrue();
		assertThat(ids.add(ProfileSkillId.forName(102L, "Java"))).isTrue();
	}

	@Test
	void aSkillRequiresAProfileWithAnAssignedStudentId() {
		Profile unsaved = new Profile(new Account("new@example.test", "test-only-hash"));

		assertThrows(IllegalArgumentException.class, () -> new ProfileSkill(null, "Java"));
		assertThrows(IllegalArgumentException.class, () -> new ProfileSkill(unsaved, "Java"));
		assertThrows(IllegalArgumentException.class, () -> ProfileSkillId.forName(null, "Java"));
	}
}
