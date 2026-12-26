package io.github.hemantkarache.skillbridge.planning;

import org.springframework.data.jpa.repository.JpaRepository;

/** Each account can have at most one current goal, keyed by its student ID. */
public interface StudyGoalRepository extends JpaRepository<StudyGoal, Long> {
}
