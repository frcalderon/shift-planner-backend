package com.frcalderon.shiftplanner.notification.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.javamail.JavaMailSender;

import com.frcalderon.shiftplanner.notification.domain.EmailSender;
import com.frcalderon.shiftplanner.notification.infrastructure.adapter.out.mail.NoOpEmailSender;
import com.frcalderon.shiftplanner.notification.infrastructure.adapter.out.mail.SmtpEmailSender;

class MailConfigTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(MailConfig.class);

	@Test
	void withoutConfigurationItUsesTheNoOpSenderAndNeedsNoMailSender() {
		runner.run(context -> {
			assertThat(context).hasNotFailed().hasSingleBean(EmailSender.class);
			assertThat(context.getBean(EmailSender.class)).isInstanceOf(NoOpEmailSender.class);
			assertThat(context).doesNotHaveBean(JavaMailSender.class);
		});
	}

	@Test
	void disabledUsesTheNoOpSender() {
		runner.withPropertyValues("app.mail.enabled=false").run(context -> assertThat(context.getBean(EmailSender.class))
				.isInstanceOf(NoOpEmailSender.class));
	}

	@Test
	void enabledUsesTheSmtpSender() {
		runner.withBean(JavaMailSender.class, () -> mock(JavaMailSender.class))
				.withPropertyValues("app.mail.enabled=true", "app.mail.from=noreply@example.com")
				.run(context -> assertThat(context.getBean(EmailSender.class)).isInstanceOf(SmtpEmailSender.class));
	}

	@Test
	void enabledWithoutFromFailsStartup() {
		runner.withBean(JavaMailSender.class, () -> mock(JavaMailSender.class))
				.withPropertyValues("app.mail.enabled=true").run(context -> assertThat(context).hasFailed());
	}

	@Test
	void enabledWithoutMailHostFailsStartupWithAClearMessage() {
		runner.withPropertyValues("app.mail.enabled=true", "app.mail.from=noreply@example.com")
				.run(context -> assertThat(context).hasFailed().getFailure()
						.hasStackTraceContaining("spring.mail.host is required"));
	}

}
