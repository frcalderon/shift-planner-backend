package com.frcalderon.shiftplanner.notification.infrastructure.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableAsync;

import com.frcalderon.shiftplanner.notification.domain.EmailSender;
import com.frcalderon.shiftplanner.notification.infrastructure.adapter.out.mail.NoOpEmailSender;
import com.frcalderon.shiftplanner.notification.infrastructure.adapter.out.mail.SmtpEmailSender;

@Configuration(proxyBeanMethods = false)
@EnableAsync
@EnableConfigurationProperties(MailProperties.class)
public class MailConfig {

	private static final int MAX_ATTEMPTS = 3;
	private static final double BACKOFF_MULTIPLIER = 4;

	@Bean
	@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "true")
	EmailSender smtpEmailSender(ObjectProvider<JavaMailSender> mailSender, MailProperties properties) {
		var sender = mailSender.getIfAvailable();
		if (sender == null) {
			throw new IllegalStateException("spring.mail.host is required when app.mail.enabled=true");
		}
		return new SmtpEmailSender(sender, properties.from());
	}

	@Bean
	@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "false", matchIfMissing = true)
	EmailSender noOpEmailSender() {
		return new NoOpEmailSender();
	}

	@Bean
	RetryTemplate mailRetryTemplate(MailProperties properties) {
		return new RetryTemplate(RetryPolicy.builder().maxRetries(MAX_ATTEMPTS - 1).delay(properties.retryDelay())
				.multiplier(BACKOFF_MULTIPLIER).build());
	}

}
