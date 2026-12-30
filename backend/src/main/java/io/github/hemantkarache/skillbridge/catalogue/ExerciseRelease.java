package io.github.hemantkarache.skillbridge.catalogue;

import java.util.List;
import java.util.function.Supplier;

/** Validate each release separately so a broken update cannot disable earlier releases. */
public final class ExerciseRelease {

	private final String revision;
	private final ExerciseCatalogue catalogue;
	private final RuntimeException failure;

	public ExerciseRelease(String revision, Supplier<List<Exercise>> exercises) {
		this.revision = revision;
		ExerciseCatalogue validated = null;
		RuntimeException problem = null;
		try {
			validated = new ExerciseCatalogue(revision, exercises.get());
		} catch (IllegalArgumentException | NullPointerException invalidDefinition) {
			// Keep the diagnostic on the server. Only public exercise titles may reach the student.
			System.getLogger(ExerciseRelease.class.getName()).log(System.Logger.Level.WARNING,
					"Invalid built-in exercise catalogue " + revision, invalidDefinition);
			problem = invalidDefinition;
		}
		catalogue = validated;
		failure = problem;
	}

	public String revision() {
		return revision;
	}

	public ExerciseCatalogue catalogue() {
		if (failure != null) {
			throw new Unavailable(revision, failure);
		}
		return catalogue;
	}

	public static final class Unavailable extends IllegalArgumentException {

		Unavailable(String revision, Throwable cause) {
			super("Exercise catalogue unavailable: " + revision, cause);
		}

		public List<String> blockedExercises() {
			return getCause() instanceof ExerciseCatalogue.DependencyCycle cycle
					? cycle.blockedTitles() : List.of();
		}
	}
}
