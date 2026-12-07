package com.frcalderon.shiftplanner.notification.infrastructure.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.mail")
public record MailProperties(boolean enabled, String from, Duration retryDelay) {

	public MailProperties {
		if (enabled && (from == null || from.isBlank())) {
			throw new IllegalArgumentException("app.mail.from is required when app.mail.enabled=true");
		}
		retryDelay = retryDelay == null ? Duration.ofSeconds(1) : retryDelay;
	}

}
