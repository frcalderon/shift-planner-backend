package com.frcalderon.shiftplanner.week;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

// Monday 2026-12-07 10:00 in Madrid: 2026-W43 has ended, 2026-W50 (the current one) has not
@TestConfiguration(proxyBeanMethods = false)
class FixedClockConfig {

	@Bean
	@Primary
	Clock fixedClock() {
		var zone = ZoneId.of("Europe/Madrid");
		return Clock.fixed(ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, zone).toInstant(), zone);
	}

}
