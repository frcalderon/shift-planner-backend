package com.frcalderon.shiftplanner.planning;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class AssignmentHoursApiIT {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	private String storeId;

	@BeforeEach
	void cleanAndCreateStore() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		jdbc.execute("truncate table stores, employees cascade");
		storeId = id(client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Centro\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		openAllWeek(storeId);
	}

	@Test
	void assignmentWithoutShiftsHasZeroPlannedHours() {
		var assignment = createAssignment("Ana", "ana@example.com", "30");

		var body = hours(assignment);

		assertThat(body).contains("\"contractedHours\":30.00", "\"plannedHours\":0.00", "\"difference\":-30.00");
	}

	@Test
	void splitShiftsAndQuarterHoursAddUpAndDifferenceCanBeNegativeZeroOrPositive() {
		var assignment = createAssignment("Ana", "ana@example.com", "8.25");
		shift(assignment, 1, "09:00", "13:00");
		shift(assignment, 1, "17:00", "21:00");

		assertThat(hours(assignment)).contains("\"plannedHours\":8.00", "\"difference\":-0.25");

		shift(assignment, 2, "09:45", "10:00");
		assertThat(hours(assignment)).contains("\"plannedHours\":8.25", "\"difference\":0.00");

		shift(assignment, 3, "09:00", "10:30");
		assertThat(hours(assignment)).contains("\"plannedHours\":9.75", "\"difference\":1.50");
	}

	@Test
	void shiftsOfOtherAssignmentsDoNotCount() {
		var mine = createAssignment("Ana", "ana@example.com", "20");
		var other = createAssignment("Bea", "bea@example.com", "20");
		shift(mine, 1, "09:00", "13:00");
		shift(other, 1, "09:00", "17:00");

		assertThat(hours(mine)).contains("\"plannedHours\":4.00");
		assertThat(hours(other)).contains("\"plannedHours\":8.00");
	}

	@Test
	void updatingTheContractedHoursChangesTheDifference() {
		var assignment = createAssignment("Ana", "ana@example.com", "20");
		shift(assignment, 1, "09:00", "13:00");

		client.put().uri("/api/v1/assignments/" + assignment).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).body("{\"contractedHours\":4}").exchange()
				.expectStatus().isOk();

		assertThat(hours(assignment)).contains("\"contractedHours\":4.00", "\"difference\":0.00");
	}

	@Test
	void unknownAssignmentReturns404AndMissingTokenReturns401() {
		client.get().uri("/api/v1/assignments/" + UUID.randomUUID() + "/hours").exchange().expectStatus()
				.isNotFound().expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		client.mutate().defaultHeaders(headers -> headers.remove("Authorization")).build().get()
				.uri("/api/v1/assignments/" + UUID.randomUUID() + "/hours").exchange().expectStatus()
				.isUnauthorized();
	}

	private String hours(String assignment) {
		var body = client.get().uri("/api/v1/assignments/" + assignment + "/hours").exchange().expectStatus().isOk()
				.expectBody().returnResult().getResponseBodyContent();
		return new String(body);
	}

	private String createAssignment(String name, String email, String contractedHours) {
		var employee = id(client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"defaultContractedHours\":10}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
		return id(client.post().uri("/api/v1/stores/" + storeId + "/weeks/2026/43/assignments")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"employeeId\":\"" + employee + "\",\"contractedHours\":" + contractedHours + "}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
	}

	private void shift(String assignment, int day, String start, String end) {
		client.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body("{\"assignmentId\":\"" + assignment + "\",\"dayOfWeek\":" + day + ",\"startTime\":\"" + start
						+ "\",\"endTime\":\"" + end + "\"}").exchange().expectStatus().isCreated();
	}

	private void setDefaultHours(String store, String opensAt, String closesAt, int closedDay) {
		var days = IntStream.rangeClosed(1, 7).mapToObj(d -> d == closedDay
				? "{\"dayOfWeek\":%d,\"closed\":true}".formatted(d)
				: "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"%s\",\"closesAt\":\"%s\"}"
						.formatted(d, opensAt, closesAt)).collect(Collectors.joining(","));
		client.put().uri("/api/v1/stores/" + store + "/default-hours").contentType(MediaType.APPLICATION_JSON)
				.body("{\"days\":[" + days + "]}").exchange().expectStatus().isOk();
	}

	private void openAllWeek(String store) {
		setDefaultHours(store, "00:00", "23:45", 0);
	}

	private static String id(byte[] body) {
		var matcher = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

}
