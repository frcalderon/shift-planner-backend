package com.frcalderon.shiftplanner.shared.infrastructure.config;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import com.frcalderon.shiftplanner.shared.domain.security.CurrentUser;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUserProvider;

@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "auditorAware", dateTimeProviderRef = "auditingDateTimeProvider")
class JpaAuditingConfig {

	static final String SYSTEM_AUDITOR = "system";

	@Bean
	AuditorAware<String> auditorAware(CurrentUserProvider currentUser) {
		return () -> Optional.of(currentUser.current().map(CurrentUser::username).orElse(SYSTEM_AUDITOR));
	}

	// PostgreSQL stores microseconds: truncating keeps the returned value equal to the persisted one
	@Bean
	DateTimeProvider auditingDateTimeProvider() {
		return () -> Optional.of(Instant.now().truncatedTo(ChronoUnit.MICROS));
	}

}
