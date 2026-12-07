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
class DefaultHoursApiIT {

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
		storeId = insertStore("Hours ApiIT");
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

	private RestTestClient.ResponseSpec put(UUID id, String body) {
		return client.put().uri("/api/v1/stores/{id}/default-hours", id).contentType(MediaType.APPLICATION_JSON)
				.body(body).exchange();
	}

	private RestTestClient.ResponseSpec get(UUID id) {
		return client.get().uri("/api/v1/stores/{id}/default-hours", id).exchange();
	}

	@Test
	void fullLifecycle() {
		get(storeId).expectStatus().isOk().expectBody()
				.jsonPath("$.days.length()").isEqualTo(7)
				.jsonPath("$.days[0].dayOfWeek").isEqualTo(1)
				.jsonPath("$.days[0].closed").isEqualTo(true)
				.jsonPath("$.days[0].opensAt").isEmpty()
				.jsonPath("$.days[6].dayOfWeek").isEqualTo(7);

		put(storeId, week("09:00", "18:00")).expectStatus().isOk().expectBody()
				.jsonPath("$.days[0].opensAt").isEqualTo("09:00")
				.jsonPath("$.days[6].closed").isEqualTo(true);
		get(storeId).expectStatus().isOk().expectBody()
				.jsonPath("$.days[5].closesAt").isEqualTo("18:00")
				.jsonPath("$.days[6].opensAt").isEmpty();

		put(storeId, week("08:30", "23:45")).expectStatus().isOk();
		get(storeId).expectStatus().isOk().expectBody()
				.jsonPath("$.days[0].opensAt").isEqualTo("08:30")
				.jsonPath("$.days[0].closesAt").isEqualTo("23:45");
	}

	@Test
	void putAcceptsAnyDayOrderAndReturnsMondayToSunday() {
		var reversed = IntStream.iterate(7, d -> d >= 1, d -> d - 1)
				.mapToObj(d -> "{\"dayOfWeek\":%d,\"closed\":true}".formatted(d)).collect(Collectors.joining(","));

		put(storeId, "{\"days\":[" + reversed + "]}").expectStatus().isOk().expectBody()
				.jsonPath("$.days[0].dayOfWeek").isEqualTo(1)
				.jsonPath("$.days[6].dayOfWeek").isEqualTo(7);
	}

	@Test
	void unknownStoreReturns404() {
		var unknown = UUID.randomUUID();

		get(unknown).expectStatus().isNotFound().expectHeader().contentTypeCompatibleWith("application/problem+json");
		put(unknown, week("09:00", "18:00")).expectStatus().isNotFound();
	}

	@Test
	void invalidPutReturns400WithErrorsAndKeepsPreviousHours() {
		put(storeId, week("09:00", "18:00")).expectStatus().isOk();

		put(storeId, week("09:07", "18:00")).expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("days[0].opensAt")
				.jsonPath("$.errors[0].code").isEqualTo("InvalidTimeGranularity");
		put(storeId, week("18:00", "09:00")).expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidTimeRange");
		put(storeId, "{\"days\":[]}").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidDayCount");

		get(storeId).expectBody().jsonPath("$.days[0].opensAt").isEqualTo("09:00");
	}

	@Test
	void concurrentPutsNeverFailAndLeaveOneOfTheSnapshots() throws Exception {
		var bodies = List.of(week("08:00", "16:00"), week("10:00", "20:00"));
		List<Callable<Integer>> tasks = IntStream.range(0, 16).<Callable<Integer>>mapToObj(i -> () -> {
			var result = client.put().uri("/api/v1/stores/{id}/default-hours", storeId)
					.contentType(MediaType.APPLICATION_JSON).body(bodies.get(i % 2)).exchange().returnResult();
			return result.getStatus().value();
		}).toList();

		try (var executor = Executors.newFixedThreadPool(8)) {
			for (var future : executor.invokeAll(tasks)) {
				assertThat(future.get()).isEqualTo(200);
			}
		}

		var opens = jdbc.queryForList("select distinct opens_at::text from store_default_hours "
				+ "where store_id = ? and not closed", String.class, storeId);
		assertThat(opens).hasSize(1);
	}

	@Test
	void deletingTheStoreRemovesItsHoursAndOtherStoresAreUntouched() {
		var other = insertStore("Hours ApiIT other");
		put(storeId, week("09:00", "18:00")).expectStatus().isOk();
		put(other, week("10:00", "14:00")).expectStatus().isOk();

		client.delete().uri("/api/v1/stores/{id}", storeId).header("If-Match", "0").exchange()
				.expectStatus().isNoContent();

		assertThat(jdbc.queryForObject("select count(*) from store_default_hours where store_id = ?", Integer.class,
				storeId)).isZero();
		get(other).expectStatus().isOk().expectBody().jsonPath("$.days[0].opensAt").isEqualTo("10:00");
		get(storeId).expectStatus().isNotFound();
	}

}
