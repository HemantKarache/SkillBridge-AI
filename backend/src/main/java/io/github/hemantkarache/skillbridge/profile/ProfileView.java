package io.github.hemantkarache.skillbridge.profile;

import java.util.List;

/** The same editable values and server revisions are returned after a read or save. */
public record ProfileView(String education, List<String> skills, long profileRev, long skillRev) {

	public ProfileView {
		skills = List.copyOf(skills);
	}

	@Override
	public String toString() {
		return "ProfileView[redacted]";
	}
}
