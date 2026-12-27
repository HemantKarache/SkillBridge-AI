package io.github.hemantkarache.skillbridge.planning;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PlanningConfiguration {

	@Bean
	Clock studyClock() {
		return Clock.systemUTC();
	}
}
