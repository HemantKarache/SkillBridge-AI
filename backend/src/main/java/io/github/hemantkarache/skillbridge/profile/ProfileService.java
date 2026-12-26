package io.github.hemantkarache.skillbridge.profile;

import io.github.hemantkarache.skillbridge.identity.Account;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {

	private final ProfileRepository profiles;

	public ProfileService(ProfileRepository profiles) {
		this.profiles = profiles;
	}

	// Only create the initial profile as part of an existing transaction.
	@Transactional(propagation = Propagation.MANDATORY)
	public void createEmptyProfile(Account account) {
		profiles.save(new Profile(account));
	}
}
