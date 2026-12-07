package com.frcalderon.shiftplanner.notification.infrastructure.adapter.out.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.frcalderon.shiftplanner.notification.domain.EmailMessage;
import com.frcalderon.shiftplanner.notification.domain.EmailSender;

public class NoOpEmailSender implements EmailSender {

	private static final Logger log = LoggerFactory.getLogger(NoOpEmailSender.class);

	@Override
	public void send(EmailMessage message) {
		log.debug("Email sending is disabled, skipping a message with subject '{}'", message.subject());
	}

}
