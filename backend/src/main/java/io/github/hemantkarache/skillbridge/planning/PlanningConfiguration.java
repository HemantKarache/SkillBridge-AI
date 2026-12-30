package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;

import io.github.hemantkarache.skillbridge.catalogue.ExerciseRelease;
import io.github.hemantkarache.skillbridge.catalogue.ExerciseReleases;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PlanningConfiguration {

	@Bean
	ExerciseRelease currentExerciseRelease() {
		return ExerciseReleases.CURRENT;
	}

	@Bean
	Clock studyClock() {
		return Clock.systemUTC();
	}
}
