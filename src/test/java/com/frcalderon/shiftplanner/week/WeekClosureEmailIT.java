package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetup;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(FixedClockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class WeekClosureEmailIT {

	private static final String CLOSE_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/close";
	private static final int SMTP_PORT = freePort();

	@RegisterExtension
	static final GreenMailExtension GREEN_MAIL = new GreenMailExtension(new ServerSetup(SMTP_PORT, "127.0.0.1", "smtp"));

	@DynamicPropertySource
	static void mail(DynamicPropertyRegistry registry) {
		registry.add("app.mail.enabled", () -> "true");
		registry.add("app.mail.from", () -> "shift-planner@example.com");
		registry.add("app.mail.retry-delay", () -> "50ms");
		registry.add("spring.mail.host", () -> "127.0.0.1");
		registry.add("spring.mail.port", () -> SMTP_PORT);
	}

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	@MockitoSpyBean
	private WeekClosureRepository closures;

	private String storeId;
	private WeekFixtures.Assignment[] plan;

	@BeforeEach
	void cleanAndCreateWeek() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		var fixtures = new WeekFixtures(client);
		jdbc.execute("truncate table stores, employees cascade");
		storeId = fixtures.store("Centro");
		plan = fixtures.threeEmployees(storeId, 2026, 43);
	}

	@Test
	void closingTheWeekEmailsEachEmployeeOnceWithTheirScheduleAndBalance() throws Exception {
		close(2026, 43).expectStatus().isCreated();

		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 3);

		Map<String, String> textByRecipient = Arrays.stream(GREEN_MAIL.getReceivedMessages())
				.collect(Collectors.toMap(WeekClosureEmailIT::recipient, WeekClosureEmailIT::text));
		assertThat(textByRecipient).containsOnlyKeys("ana@example.com", "bea@example.com", "carla@example.com");
		assertThat(textByRecipient.get("ana@example.com")).contains("Hola Ana,", "en Centro",
				"lunes 19 de octubre de 2026: 09:00–13:00, 17:00–21:00", "miércoles 21 de octubre de 2026: Libre",
				"Horas contratadas: 8,00 h", "Horas planificadas: 12,00 h", "Diferencia: +4,00 h",
				"Saldo actual: +4,00 h");
		assertThat(textByRecipient.get("bea@example.com")).contains("Hola Bea,", "lunes 19 de octubre de 2026: 09:45–14:00",
				"Diferencia: -5,75 h", "Saldo actual: -5,75 h");
		assertThat(textByRecipient.get("carla@example.com")).contains("Hola Carla,", "Diferencia: 0,00 h",
				"Saldo actual: 0,00 h");
		for (var message : GREEN_MAIL.getReceivedMessages()) {
			assertThat(message.getSubject()).isEqualTo("Tu horario de la semana 2026-W43");
			assertThat(message.getFrom()[0].toString()).isEqualTo("shift-planner@example.com");
		}
	}

	@Test
	void aConflictingClosureSendsNoAdditionalEmails() {
		close(2026, 43).expectStatus().isCreated();
		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 3);

		close(2026, 43).expectStatus().isEqualTo(409);
		close(2026, 50).expectStatus().isEqualTo(409);

		await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3))
				.untilAsserted(() -> assertThat(GREEN_MAIL.getReceivedMessages()).hasSize(3));
	}

	@Test
	void aRolledBackClosureSendsNoEmails() {
		doThrow(new IllegalStateException("boom")).when(closures).save(any());

		close(2026, 43).expectStatus().is5xxServerError();

		await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3))
				.untilAsserted(() -> assertThat(GREEN_MAIL.getReceivedMessages()).isEmpty());
		assertThat(count("week_closures")).isZero();
	}

	@Test
	void theClosureSucceedsWhenTheSmtpServerIsDownAndTheFailureIsLoggedWithIdsOnly(CapturedOutput output) {
		GREEN_MAIL.stop();

		close(2026, 43).expectStatus().isCreated();

		assertThat(count("week_closures")).isEqualTo(1);
		assertThat(count("balance_movements")).isEqualTo(2);
		await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
			var warnings = output.getAll().lines().filter(line -> line.contains("Could not email employee")).toList();
			assertThat(warnings).hasSize(3);
			for (var assignment : plan) {
				assertThat(warnings).anyMatch(line -> line.contains(assignment.employeeId()));
			}
		});
		assertThat(output.getAll()).doesNotContain("@example.com");
	}

	private RestTestClient.ResponseSpec close(int year, int week) {
		return client.post().uri(CLOSE_URI, storeId, year, week).exchange();
	}

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

	private static String recipient(MimeMessage message) {
		try {
			return message.getAllRecipients()[0].toString();
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static String text(MimeMessage message) {
		try {
			return plainText(message);
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static String plainText(Part part) throws Exception {
		if (part.isMimeType("text/plain")) {
			return (String) part.getContent();
		}
		if (part.getContent() instanceof Multipart multipart) {
			for (int i = 0; i < multipart.getCount(); i++) {
				BodyPart body = multipart.getBodyPart(i);
				var found = plainText(body);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	private static int freePort() {
		try (var socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

}
