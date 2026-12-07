package com.frcalderon.shiftplanner.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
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
class WeekScheduleApiIT {

	private static final String URI = "/api/v1/stores/{id}/schedules/{year}/{week}";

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
		storeId = insertStore("Week ApiIT");
	}

	private UUID insertStore(String name) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, ?, 'test', 'test')", id, name);
		return id;
	}

	private static String week(String opensAt, String closesAt) {
		return "{\"days\":[" + IntStream.rangeClosed(1, 7).mapToObj(d -> d == 7
				? "{\"dayOfWeek\":7,\"closed\":true}"
				: "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"%s\",\"closesAt\":\"%s\"}".formatted(d, opensAt,
						closesAt)).collect(Collectors.joining(",")) + "]}";
	}

	private RestTestClient.ResponseSpec put(UUID id, int year, int week, String body) {
		return client.put().uri(URI, id, year, week).contentType(MediaType.APPLICATION_JSON).body(body).exchange();
	}

	private RestTestClient.ResponseSpec get(UUID id, int year, int week) {
		return client.get().uri(URI, id, year, week).exchange();
	}

	private RestTestClient.ResponseSpec delete(UUID id, int year, int week) {
		return client.delete().uri(URI, id, year, week).exchange();
	}

	@Test
	void fullLifecycle() {
		get(storeId, 2026, 43).expectStatus().isNotFound();

		put(storeId, 2026, 43, week("09:00", "18:00")).expectStatus().isOk().expectBody()
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(43)
				.jsonPath("$.days[0].opensAt").isEqualTo("09:00")
				.jsonPath("$.days[6].closed").isEqualTo(true);
		get(storeId, 2026, 43).expectStatus().isOk().expectBody().jsonPath("$.days[5].closesAt").isEqualTo("18:00");

		put(storeId, 2026, 43, week("10:00", "23:45")).expectStatus().isOk();
		get(storeId, 2026, 43).expectBody().jsonPath("$.days[0].opensAt").isEqualTo("10:00");

		delete(storeId, 2026, 43).expectStatus().isNoContent();
		get(storeId, 2026, 43).expectStatus().isNotFound();
		delete(storeId, 2026, 43).expectStatus().isNotFound();
	}

	@Test
	void week53IsValidInALongYearAndInvalidInAShortOne() {
		put(storeId, 2026, 53, week("09:00", "18:00")).expectStatus().isOk();
		get(storeId, 2026, 53).expectStatus().isOk();

		put(storeId, 2025, 53, week("09:00", "18:00")).expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("week")
				.jsonPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		get(storeId, 2025, 53).expectStatus().isBadRequest();
		delete(storeId, 2025, 53).expectStatus().isBadRequest();
		get(storeId, 2026, 0).expectStatus().isBadRequest();
		get(storeId, 2026, 54).expectStatus().isBadRequest();
	}

	@Test
	void unknownStoreReturns404ForEveryOperation() {
		var unknown = UUID.randomUUID();

		get(unknown, 2026, 43).expectStatus().isNotFound();
		put(unknown, 2026, 43, week("09:00", "18:00")).expectStatus().isNotFound();
		delete(unknown, 2026, 43).expectStatus().isNotFound();
	}

	@Test
	void invalidBodyReturns400AndKeepsThePreviousOverride() {
		put(storeId, 2026, 43, week("09:00", "18:00")).expectStatus().isOk();

		put(storeId, 2026, 43, week("18:00", "09:00")).expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidTimeRange")
				.jsonPath("$.errors[0].field").isEqualTo("days[0].closesAt");

		get(storeId, 2026, 43).expectBody().jsonPath("$.days[0].opensAt").isEqualTo("09:00");
	}

	@Test
	void overridesAreIndependentAndDoNotAlterDefaultHours() {
		var other = insertStore("Week ApiIT other");
		put(storeId, 2026, 43, week("09:00", "18:00")).expectStatus().isOk();

		get(storeId, 2026, 44).expectStatus().isNotFound();
		get(storeId, 2025, 43).expectStatus().isNotFound();
		get(other, 2026, 43).expectStatus().isNotFound();
		client.get().uri("/api/v1/stores/{id}/default-hours", storeId).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.days[0].closed").isEqualTo(true);
	}

	@Test
	void concurrentPutsNeverFail() throws Exception {
		var bodies = List.of(week("08:00", "16:00"), week("10:00", "20:00"));
		List<Callable<Integer>> tasks = IntStream.range(0, 16).<Callable<Integer>>mapToObj(i -> () -> client.put()
				.uri(URI, storeId, 2026, 43).contentType(MediaType.APPLICATION_JSON).body(bodies.get(i % 2)).exchange()
				.returnResult().getStatus().value()).toList();

		try (var executor = Executors.newFixedThreadPool(8)) {
			for (var future : executor.invokeAll(tasks)) {
				assertThat(future.get()).isEqualTo(200);
			}
		}

		assertThat(jdbc.queryForList("select distinct opens_at::text from store_schedules "
				+ "where store_id = ? and not closed", String.class, storeId)).hasSize(1);
	}

	@Test
	void deletingTheStoreRemovesItsOverrides() {
		put(storeId, 2026, 43, week("09:00", "18:00")).expectStatus().isOk();

		client.delete().uri("/api/v1/stores/{id}", storeId).header("If-Match", "0").exchange()
				.expectStatus().isNoContent();

		assertThat(jdbc.queryForObject("select count(*) from store_schedules where store_id = ?", Integer.class,
				storeId)).isZero();
	}

}
