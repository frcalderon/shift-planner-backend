package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetup;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@ExtendWith(OutputCaptureExtension.class)
class WeekPublicationEmailIT {

	private static final String PUBLISH_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/publish";
	private static final int YEAR = 2099;
	private static final int WEEK = 10;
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

	private String storeId;
	private WeekFixtures.Assignment[] plan;

	@BeforeEach
	void cleanAndCreateWeek() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		var fixtures = new WeekFixtures(client);
		jdbc.execute("truncate table stores, employees cascade");
		storeId = fixtures.store("Centro");
		plan = fixtures.threeEmployees(storeId, YEAR, WEEK);
	}

	@Test
	void theFirstPublicationEmailsEachEmployeeTheirScheduleWithoutBalance() throws Exception {
		publish().expectStatus().isCreated();

		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 3);

		var byRecipient = textByRecipient();
		assertThat(byRecipient).containsOnlyKeys("ana@example.com", "bea@example.com", "carla@example.com");
		assertThat(byRecipient.get("ana@example.com")).contains("Hola Ana,", "Ya está publicado tu horario", "en Centro",
				"lunes 2 de marzo de 2099: 09:00–13:00, 17:00–21:00", "miércoles 4 de marzo de 2099: Libre",
				"Horas contratadas: 8,00 h", "Horas planificadas: 12,00 h").doesNotContain("Saldo", "Diferencia");
		assertThat(byRecipient.get("bea@example.com")).contains("lunes 2 de marzo de 2099: 09:45–14:00");
		for (var message : GREEN_MAIL.getReceivedMessages()) {
			assertThat(message.getSubject()).isEqualTo("Tu horario de la semana 2099-W10");
		}
	}

	@Test
	void republishingNotifiesOnlyAffectedEmployeesAndARemovedOneGetsNoShifts() throws Exception {
		publish().expectStatus().isCreated();
		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 3);
		GREEN_MAIL.purgeEmailFromAllMailboxes();

		jdbc.update("update shifts set start_time = '10:00' where assignment_id = ?::uuid and start_time = '09:00'",
				plan[0].id());
		jdbc.update("delete from weekly_assignments where id = ?::uuid", plan[1].id());
		publish().expectStatus().isCreated();

		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 2);
		var byRecipient = textByRecipient();
		assertThat(byRecipient).containsOnlyKeys("ana@example.com", "bea@example.com");
		assertThat(byRecipient.get("ana@example.com")).contains("ha cambiado", "10:00–13:00");
		assertThat(byRecipient.get("bea@example.com")).contains("Ya no tienes turnos");
		for (var message : GREEN_MAIL.getReceivedMessages()) {
			assertThat(message.getSubject()).isEqualTo("Tu horario actualizado de la semana 2099-W10");
		}
	}

	@Test
	void aRepublicationWordsEachEmailByRecipientStatus() throws Exception {
		publish().expectStatus().isCreated();
		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 3);
		GREEN_MAIL.purgeEmailFromAllMailboxes();

		jdbc.update("update shifts set start_time = '10:00' where assignment_id = ?::uuid and start_time = '09:00'",
				plan[0].id());
		new WeekFixtures(client).assignment(storeId, "Dani", "6", YEAR, WEEK);
		publish().expectStatus().isCreated();

		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 2);
		var byRecipient = textByRecipient();
		assertThat(byRecipient).containsOnlyKeys("ana@example.com", "dani@example.com");
		assertThat(byRecipient.get("ana@example.com")).contains("ha cambiado", "10:00–13:00");
		assertThat(byRecipient.get("dani@example.com")).contains("No tienes turnos asignados esta semana")
				.doesNotContain("Ya no tienes turnos", "ha cambiado");
		var subjects = Arrays.stream(GREEN_MAIL.getReceivedMessages()).collect(
				Collectors.toMap(WeekPublicationEmailIT::recipient, WeekPublicationEmailIT::subject));
		assertThat(subjects.get("ana@example.com")).isEqualTo("Tu horario actualizado de la semana 2099-W10");
		assertThat(subjects.get("dani@example.com")).isEqualTo("Tu horario de la semana 2099-W10");
	}

	@Test
	void republishingWithoutChangesSendsNothing() throws Exception {
		publish().expectStatus().isCreated();
		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 3);

		publish().expectStatus().isCreated();

		await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3))
				.untilAsserted(() -> assertThat(GREEN_MAIL.getReceivedMessages()).hasSize(3));
	}

	@Test
	void anEmployeeWithoutShiftsGetsTheNoShiftsEmail() {
		var fixtures = new WeekFixtures(client);
		jdbc.execute("truncate table weekly_assignments cascade");
		fixtures.assignment(storeId, "Dani", "6", YEAR, WEEK);

		publish().expectStatus().isCreated();

		await().atMost(Duration.ofSeconds(10)).until(() -> GREEN_MAIL.getReceivedMessages().length == 1);
		assertThat(textByRecipient().get("dani@example.com")).contains("No tienes turnos asignados esta semana");
	}

	@Test
	void thePublicationSucceedsWhenTheSmtpServerIsDownAndTheFailureIsLoggedWithIdsOnly(CapturedOutput output) {
		GREEN_MAIL.stop();

		publish().expectStatus().isCreated();

		assertThat(jdbc.queryForObject("select count(*) from week_publications", Integer.class)).isEqualTo(1);
		await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
			var warnings = output.getAll().lines().filter(line -> line.contains("Could not email employee")).toList();
			assertThat(warnings).hasSize(3);
			for (var assignment : plan) {
				assertThat(warnings).anyMatch(line -> line.contains(assignment.employeeId()));
			}
		});
		assertThat(output.getAll()).doesNotContain("@example.com");
	}

	private RestTestClient.ResponseSpec publish() {
		return client.post().uri(PUBLISH_URI, storeId, YEAR, WEEK).exchange();
	}

	private static Map<String, String> textByRecipient() {
		return Arrays.stream(GREEN_MAIL.getReceivedMessages())
				.collect(Collectors.toMap(WeekPublicationEmailIT::recipient, WeekPublicationEmailIT::text));
	}

	private static String recipient(MimeMessage message) {
		try {
			return message.getAllRecipients()[0].toString();
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static String subject(MimeMessage message) {
		try {
			return message.getSubject();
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
