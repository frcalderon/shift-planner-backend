package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(FixedClockConfig.class)
class WeekClosureConcurrencyIT {

	private static final int PARALLEL_REQUESTS = 12;
	private static final String CLOSE_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/close";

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
		plan = fixtures.threeEmployees(storeId, 2026, 43);
	}

	@Test
	void parallelClosuresOfTheSameWeekYieldExactlyOneCreatedAndTheRestConflict() throws Exception {
		var start = new CountDownLatch(1);
		var statuses = new ArrayList<Integer>();
		var codes = new ArrayList<String>();
		try (var executor = Executors.newFixedThreadPool(PARALLEL_REQUESTS)) {
			var futures = new ArrayList<Future<Integer>>();
			for (int i = 0; i < PARALLEL_REQUESTS; i++) {
				futures.add(executor.submit(() -> {
					start.await();
					var result = client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().returnResult();
					if (result.getStatus().value() == 409) {
						synchronized (codes) {
							codes.add(new String(result.getResponseBodyContent()));
						}
					}
					return result.getStatus().value();
				}));
			}
			start.countDown();
			for (var future : futures) {
				statuses.add(future.get(60, TimeUnit.SECONDS));
			}
		}

		assertThat(statuses.stream().filter(s -> s == 201)).hasSize(1);
		assertThat(statuses.stream().filter(s -> s == 409)).hasSize(PARALLEL_REQUESTS - 1);
		assertThat(codes).allSatisfy(body -> assertThat(body).contains("WEEK_ALREADY_CLOSED"));
		assertThat(count("week_closures")).isEqualTo(1);
		assertThat(count("balance_movements")).isEqualTo(2);
		client.get().uri("/api/v1/employees/{id}", plan[0].employeeId()).exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.currentBalance").isEqualTo(4.0);
		client.get().uri("/api/v1/employees/{id}", plan[1].employeeId()).exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.currentBalance").isEqualTo(-5.75);
	}

	@Test
	void theUniqueIndexOfTheMovementsBlocksConsolidatingAnEmployeeTwiceEvenWithoutTheClosure() {
		new WeekFixtures(client).close(storeId, 2026, 43);
		jdbc.execute("delete from week_closures");

		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_ALREADY_CLOSED");

		assertThat(count("week_closures")).isZero();
		assertThat(count("balance_movements")).isEqualTo(2);
		client.get().uri("/api/v1/employees/{id}", plan[0].employeeId()).exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.currentBalance").isEqualTo(4.0);
	}

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

}
