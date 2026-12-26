package io.github.hemantkarache.skillbridge.profile;

import org.springframework.data.jpa.repository.JpaRepository;

/** The profile ID is the student ID generated for the account. */
public interface ProfileRepository extends JpaRepository<Profile, Long> {
}
