package com.frcalderon.shiftplanner.schedule;

import java.util.UUID;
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
class EffectiveScheduleApiIT {

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID storeId;

	@BeforeEach
	void authenticateAsAdmin() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
	}

	@BeforeEach
	void createStore() {
		jdbc.execute("truncate table stores cascade");
		storeId = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, 'Effective ApiIT', 'test', 'test')",
				storeId);
	}

	private static String week(String opensAt, String closesAt) {
		return "{\"days\":[" + IntStream.rangeClosed(1, 7).mapToObj(d -> d == 7
				? "{\"dayOfWeek\":7,\"closed\":true}"
				: "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"%s\",\"closesAt\":\"%s\"}".formatted(d, opensAt,
						closesAt)).collect(Collectors.joining(",")) + "]}";
	}

	private void putDefault(String body) {
		client.put().uri("/api/v1/stores/{id}/default-hours", storeId).contentType(MediaType.APPLICATION_JSON)
				.body(body).exchange().expectStatus().isOk();
	}

	private void putOverride(int year, int week, String body) {
		client.put().uri("/api/v1/stores/{id}/schedules/{y}/{w}", storeId, year, week)
				.contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().isOk();
	}

	private RestTestClient.ResponseSpec effective(UUID id, int year, int week) {
		return client.get().uri("/api/v1/stores/{id}/weeks/{y}/{w}/effective-schedule", id, year, week).exchange();
	}

	@Test
	void nothingConfiguredIsDefaultAllClosed() {
		effective(storeId, 2026, 43).expectStatus().isOk().expectBody()
				.jsonPath("$.source").isEqualTo("DEFAULT")
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(43)
				.jsonPath("$.days.length()").isEqualTo(7)
				.jsonPath("$.days[0].closed").isEqualTo(true)
				.jsonPath("$.days[6].closed").isEqualTo(true);
	}

	@Test
	void defaultHoursApplyWhenThereIsNoOverride() {
		putDefault(week("09:00", "18:00"));

		effective(storeId, 2026, 43).expectBody()
				.jsonPath("$.source").isEqualTo("DEFAULT")
				.jsonPath("$.days[0].opensAt").isEqualTo("09:00");
	}

	@Test
	void overrideWinsAndDeletingItRestoresTheDefault() {
		putDefault(week("09:00", "18:00"));
		putOverride(2026, 43, week("10:00", "14:00"));

		effective(storeId, 2026, 43).expectBody()
				.jsonPath("$.source").isEqualTo("OVERRIDE")
				.jsonPath("$.days[0].opensAt").isEqualTo("10:00");

		client.delete().uri("/api/v1/stores/{id}/schedules/2026/43", storeId).exchange()
				.expectStatus().isNoContent();

		effective(storeId, 2026, 43).expectBody()
				.jsonPath("$.source").isEqualTo("DEFAULT")
				.jsonPath("$.days[0].opensAt").isEqualTo("09:00");
	}

	@Test
	void otherWeeksAreNotAffectedAndDefaultChangesDoNotTouchAnOverride() {
		putDefault(week("09:00", "18:00"));
		putOverride(2026, 43, week("10:00", "14:00"));

		effective(storeId, 2026, 44).expectBody().jsonPath("$.source").isEqualTo("DEFAULT");

		putDefault(week("08:00", "20:00"));
		effective(storeId, 2026, 43).expectBody()
				.jsonPath("$.source").isEqualTo("OVERRIDE")
				.jsonPath("$.days[0].opensAt").isEqualTo("10:00");
		effective(storeId, 2026, 44).expectBody().jsonPath("$.days[0].opensAt").isEqualTo("08:00");
	}

	@Test
	void unknownStoreReturns404AndInvalidWeekReturns400() {
		effective(UUID.randomUUID(), 2026, 43).expectStatus().isNotFound();
		effective(storeId, 2025, 53).expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
	}

}
