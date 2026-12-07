package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(FixedClockConfig.class)
class ClosedWeekLockApiIT {

	private static final String PROBLEM_JSON = "application/problem+json";
	private static final String SCHEDULE_URI = "/api/v1/stores/{store}/schedules/{year}/{week}";
	private static final String WEEK_BODY = "{\"days\":[" + IntStream.rangeClosed(1, 7)
			.mapToObj(d -> "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"08:00\",\"closesAt\":\"20:00\"}".formatted(d))
			.collect(Collectors.joining(",")) + "]}";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	private WeekFixtures fixtures;
	private String storeId;
	private WeekFixtures.Assignment assignment;
	private String shiftId;

	@BeforeEach
	void createAClosedWeekWithAShiftAndAnOverride() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		fixtures = new WeekFixtures(client);
		jdbc.execute("truncate table stores, employees cascade");
		storeId = fixtures.store("Centro");
		put(SCHEDULE_URI, WEEK_BODY, storeId, 2026, 43).expectStatus().isOk();
		assignment = fixtures.assignment(storeId, "Ana", "8", 2026, 43);
		shiftId = fixtures.shift(assignment, 1, "09:00", "13:00");
		fixtures.close(storeId, 2026, 43);
	}

	@Test
	void creatingAShiftIsRejected() {
		assertClosed(client.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body("{\"assignmentId\":\"" + assignment.id() + "\",\"dayOfWeek\":2,\"startTime\":\"09:00\",\"endTime\":\"13:00\"}")
				.exchange());
		assertThat(count("shifts")).isEqualTo(1);
	}

	@Test
	void updatingAShiftIsRejectedEvenWithAStaleVersion() {
		assertClosed(client.put().uri("/api/v1/shifts/{id}", shiftId).header("If-Match", "99")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"12:00\"}").exchange());
		assertThat(jdbc.queryForObject("select day_of_week from shifts", Integer.class)).isEqualTo(1);
	}

	@Test
	void deletingAShiftIsRejected() {
		assertClosed(client.delete().uri("/api/v1/shifts/{id}", shiftId).header("If-Match", "0").exchange());
		assertThat(count("shifts")).isEqualTo(1);
	}

	@Test
	void creatingAnAssignmentIsRejected() {
		var employee = fixtures.employee("Bea");

		assertClosed(client.post().uri("/api/v1/stores/{s}/weeks/2026/43/assignments", storeId)
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employee + "\"}").exchange());
		assertThat(count("weekly_assignments")).isEqualTo(1);
	}

	@Test
	void updatingAnAssignmentIsRejected() {
		assertClosed(client.put().uri("/api/v1/assignments/{id}", assignment.id()).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).body("{\"contractedHours\":20}").exchange());
		assertThat(jdbc.queryForObject("select contracted_hours from weekly_assignments", Double.class)).isEqualTo(8.0);
	}

	@Test
	void deletingAnAssignmentIsRejected() {
		assertClosed(client.delete().uri("/api/v1/assignments/{id}", assignment.id()).header("If-Match", "0").exchange());
		assertThat(count("weekly_assignments")).isEqualTo(1);
		assertThat(count("shifts")).isEqualTo(1);
	}

	@Test
	void replacingTheWeekScheduleIsRejected() {
		assertClosed(put(SCHEDULE_URI, WEEK_BODY.replace("08:00", "07:00"), storeId, 2026, 43));
		assertThat(jdbc.queryForObject("select min(opens_at)::text from store_schedules", String.class))
				.startsWith("08:00");
	}

	@Test
	void deletingTheWeekScheduleIsRejected() {
		assertClosed(client.delete().uri(SCHEDULE_URI, storeId, 2026, 43).exchange());
		assertThat(count("store_schedules")).isEqualTo(7);
	}

	@Test
	void theSameOperationsStillWorkInAnotherWeekAndInAnotherStore() {
		var otherWeek = fixtures.assignment(storeId, "Bea", "8", 2026, 44);
		fixtures.shift(otherWeek, 1, "09:00", "13:00");
		put(SCHEDULE_URI, WEEK_BODY, storeId, 2026, 44).expectStatus().isOk();
		client.delete().uri(SCHEDULE_URI, storeId, 2026, 44).exchange().expectStatus().isNoContent();
		var otherStore = fixtures.store("Norte");
		var inOtherStore = fixtures.assignment(otherStore, "Carla", "8", 2026, 43);
		var otherShift = fixtures.shift(inOtherStore, 1, "09:00", "13:00");
		client.put().uri("/api/v1/shifts/{id}", otherShift).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"12:00\"}").exchange().expectStatus()
				.isOk();
		client.delete().uri("/api/v1/shifts/{id}", otherShift).header("If-Match", "1").exchange().expectStatus()
				.isNoContent();
	}

	@Test
	void changingTheDefaultHoursIsStillAllowedWhenTheStoreHasClosedWeeks() {
		var days = IntStream.rangeClosed(1, 7)
				.mapToObj(d -> "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"06:00\",\"closesAt\":\"22:00\"}".formatted(d))
				.collect(Collectors.joining(","));

		client.put().uri("/api/v1/stores/{id}/default-hours", storeId).contentType(MediaType.APPLICATION_JSON)
				.body("{\"days\":[" + days + "]}").exchange().expectStatus().isOk();
	}

	@Test
	void unknownResourcesStillReport404BeforeTheClosedWeek() {
		client.delete().uri("/api/v1/shifts/{id}", UUID.randomUUID()).header("If-Match", "0").exchange().expectStatus()
				.isNotFound();
		client.put().uri(SCHEDULE_URI, UUID.randomUUID(), 2026, 43).contentType(MediaType.APPLICATION_JSON)
				.body(WEEK_BODY).exchange().expectStatus().isNotFound();
	}

	private RestTestClient.ResponseSpec put(String uri, String body, Object... vars) {
		return client.put().uri(uri, vars).contentType(MediaType.APPLICATION_JSON).body(body).exchange();
	}

	private void assertClosed(RestTestClient.ResponseSpec response) {
		response.expectStatus().isEqualTo(409).expectHeader().contentTypeCompatibleWith(PROBLEM_JSON).expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_CLOSED")
				.jsonPath("$.storeId").isEqualTo(storeId)
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(43);
	}

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

}
