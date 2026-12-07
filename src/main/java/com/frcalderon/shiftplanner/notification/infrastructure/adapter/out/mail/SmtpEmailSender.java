package com.frcalderon.shiftplanner.notification.infrastructure.adapter.out.mail;

import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import com.frcalderon.shiftplanner.notification.domain.EmailMessage;
import com.frcalderon.shiftplanner.notification.domain.EmailSender;

import jakarta.mail.MessagingException;

public class SmtpEmailSender implements EmailSender {

	private final JavaMailSender mailSender;
	private final String from;

	public SmtpEmailSender(JavaMailSender mailSender, String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public void send(EmailMessage message) {
		try {
			var mime = mailSender.createMimeMessage();
			var helper = new MimeMessageHelper(mime, true, "UTF-8");
			helper.setFrom(from);
			helper.setTo(message.to());
			helper.setSubject(message.subject());
			helper.setText(message.text(), message.html());
			mailSender.send(mime);
		}
		catch (MessagingException e) {
			throw new MailPreparationException(e);
		}
	}

}
