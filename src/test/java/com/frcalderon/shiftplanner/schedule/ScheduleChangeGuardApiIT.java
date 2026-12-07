package com.frcalderon.shiftplanner.schedule;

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
class ScheduleChangeGuardApiIT {

	private static final int PAST_WEEK = 10;
	private static final int FUTURE_YEAR = 2090;

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	private String storeId;
	private String employeeId;

	@BeforeEach
	void cleanAndCreateOpenStore() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		jdbc.execute("truncate table stores, employees cascade");
		storeId = id(client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Centro\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		employeeId = id(client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Ana\",\"email\":\"ana@example.com\",\"defaultContractedHours\":20}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
		putDefaultHours("00:00", "23:45").expectStatus().isOk();
	}

	@Test
	void reducingTheDefaultHoursRejectsOnlyCurrentAndFutureWeeksWithoutOverrideAndNotClosed() {
		var past = shift(2026, PAST_WEEK, "07:00", "09:00");
		var future = shift(FUTURE_YEAR, 10, "07:00", "09:00");
		var withOverride = shift(FUTURE_YEAR, 11, "07:00", "09:00");
		putOverride(FUTURE_YEAR, 11, "00:00", "23:45").expectStatus().isOk();
		shift(FUTURE_YEAR, 12, "07:00", "09:00");
		jdbc.update("insert into week_closures (id, store_id, iso_year, week_number, closed_at, closed_by) "
				+ "values (gen_random_uuid(), ?::uuid, ?, 12, now(), 'test')", storeId, FUTURE_YEAR);

		putDefaultHours("09:00", "21:00").expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith("application/problem+json").expectBody()
				.jsonPath("$.code").isEqualTo("SCHEDULE_CONFLICTS_WITH_SHIFTS")
				.jsonPath("$.shiftIds.length()").isEqualTo(1)
				.jsonPath("$.shiftIds[0]").isEqualTo(future);
		client.get().uri("/api/v1/stores/" + storeId + "/default-hours").exchange().expectBody()
				.jsonPath("$.days[0].opensAt").isEqualTo("00:00");

		client.delete().uri("/api/v1/shifts/" + future).header("If-Match", "0").exchange().expectStatus().isNoContent();
		putDefaultHours("09:00", "21:00").expectStatus().isOk();
		client.get().uri("/api/v1/shifts/" + past).exchange().expectStatus().isOk();
		client.get().uri("/api/v1/shifts/" + withOverride).exchange().expectStatus().isOk();
	}

	@Test
	void reducingTheDefaultHoursWithoutConflictsIsAllowed() {
		shift(FUTURE_YEAR, 10, "09:00", "21:00");

		putDefaultHours("09:00", "21:00").expectStatus().isOk();
		putDefaultHours("08:00", "22:00").expectStatus().isOk();
	}

	@Test
	void replacingAnOverrideChecksThatWeekAgainstTheNewHours() {
		var inWeek = shift(FUTURE_YEAR, 10, "07:00", "09:00");
		shift(FUTURE_YEAR, 11, "07:00", "09:00");

		putOverride(FUTURE_YEAR, 10, "09:00", "21:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SCHEDULE_CONFLICTS_WITH_SHIFTS")
				.jsonPath("$.shiftIds[0]").isEqualTo(inWeek)
				.jsonPath("$.shiftIds.length()").isEqualTo(1);
		client.get().uri("/api/v1/stores/" + storeId + "/schedules/" + FUTURE_YEAR + "/10").exchange()
				.expectStatus().isNotFound();
		putOverride(FUTURE_YEAR, 10, "07:00", "21:00").expectStatus().isOk();
		putOverride(FUTURE_YEAR, 12, "09:00", "21:00").expectStatus().isOk();
	}

	@Test
	void deletingAnOverrideChecksThatWeekAgainstTheDefaultHours() {
		putOverride(FUTURE_YEAR, 10, "00:00", "23:45").expectStatus().isOk();
		var early = shift(FUTURE_YEAR, 10, "07:00", "09:00");
		putDefaultHours("09:00", "21:00").expectStatus().isOk();

		deleteOverride(FUTURE_YEAR, 10).expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SCHEDULE_CONFLICTS_WITH_SHIFTS")
				.jsonPath("$.shiftIds[0]").isEqualTo(early);
		client.get().uri("/api/v1/stores/" + storeId + "/schedules/" + FUTURE_YEAR + "/10").exchange()
				.expectStatus().isOk();

		client.delete().uri("/api/v1/shifts/" + early).header("If-Match", "0").exchange().expectStatus().isNoContent();
		deleteOverride(FUTURE_YEAR, 10).expectStatus().isNoContent();
		deleteOverride(FUTURE_YEAR, 10).expectStatus().isNotFound();
	}

	@Test
	void closedWeekIsRejectedBeforeAnyConflict() {
		shift(FUTURE_YEAR, 10, "07:00", "09:00");
		jdbc.update("insert into week_closures (id, store_id, iso_year, week_number, closed_at, closed_by) "
				+ "values (gen_random_uuid(), ?::uuid, ?, 10, now(), 'test')", storeId, FUTURE_YEAR);

		putOverride(FUTURE_YEAR, 10, "09:00", "21:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_CLOSED");
		deleteOverride(FUTURE_YEAR, 10).expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_CLOSED");
	}

	private String shift(int year, int week, String start, String end) {
		var assignment = id(client.post().uri("/api/v1/stores/" + storeId + "/weeks/" + year + "/" + week
				+ "/assignments").contentType(MediaType.APPLICATION_JSON)
				.body("{\"employeeId\":\"" + employeeId + "\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		return id(client.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body("{\"assignmentId\":\"" + assignment + "\",\"dayOfWeek\":1,\"startTime\":\"" + start
						+ "\",\"endTime\":\"" + end + "\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
	}

	private static String hoursBody(String opensAt, String closesAt) {
		return "{\"days\":[" + IntStream.rangeClosed(1, 7).mapToObj(d -> d == 7
				? "{\"dayOfWeek\":7,\"closed\":true}"
				: "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"%s\",\"closesAt\":\"%s\"}".formatted(d, opensAt,
						closesAt)).collect(Collectors.joining(",")) + "]}";
	}

	private RestTestClient.ResponseSpec putDefaultHours(String opensAt, String closesAt) {
		return client.put().uri("/api/v1/stores/" + storeId + "/default-hours")
				.contentType(MediaType.APPLICATION_JSON).body(hoursBody(opensAt, closesAt)).exchange();
	}

	private RestTestClient.ResponseSpec putOverride(int year, int week, String opensAt, String closesAt) {
		return client.put().uri("/api/v1/stores/" + storeId + "/schedules/" + year + "/" + week)
				.contentType(MediaType.APPLICATION_JSON).body(hoursBody(opensAt, closesAt)).exchange();
	}

	private RestTestClient.ResponseSpec deleteOverride(int year, int week) {
		return client.delete().uri("/api/v1/stores/" + storeId + "/schedules/" + year + "/" + week).exchange();
	}

	private static String id(byte[] body) {
		var matcher = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return UUID.fromString(matcher.group(1)).toString();
	}

}
