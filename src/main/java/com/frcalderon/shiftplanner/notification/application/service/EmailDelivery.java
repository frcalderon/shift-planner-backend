package com.frcalderon.shiftplanner.notification.application.service;

import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.notification.domain.EmailMessage;
import com.frcalderon.shiftplanner.notification.domain.EmailSender;

// Best effort: failures are isolated per employee and logged with ids and the exception type only
@Component
public class EmailDelivery {

	private static final Logger log = LoggerFactory.getLogger(EmailDelivery.class);

	private final EmailSender sender;
	private final RetryTemplate retry;

	public EmailDelivery(EmailSender sender, RetryTemplate mailRetryTemplate) {
		this.sender = sender;
		this.retry = mailRetryTemplate;
	}

	public void deliver(UUID employeeId, String source, UUID sourceId, Supplier<EmailMessage> message) {
		try {
			var built = message.get();
			retry.execute(() -> {
				sender.send(built);
				return null;
			});
		}
		catch (Exception e) {
			log.warn("Could not email employee {} for {} {}: {}", employeeId, source, sourceId,
					rootCause(e).getClass().getSimpleName());
		}
	}

	private static Throwable rootCause(Throwable e) {
		var cause = e;
		while (cause.getCause() != null && cause.getCause() != cause) {
			cause = cause.getCause();
		}
		return cause;
	}

}
