package com.frcalderon.shiftplanner.shared.infrastructure.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TimeZoneConfig {

	@Bean
	ZoneId applicationZone(@Value("${app.timezone:Europe/Madrid}") String zone) {
		return ZoneId.of(zone);
	}

	@Bean
	Clock applicationClock(ZoneId applicationZone) {
		return Clock.system(applicationZone);
	}

}
