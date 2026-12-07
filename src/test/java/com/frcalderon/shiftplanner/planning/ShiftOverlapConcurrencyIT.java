package com.frcalderon.shiftplanner.planning;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class ShiftOverlapConcurrencyIT {

	private static final int PARALLEL_REQUESTS = 12;

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	private final List<String> assignmentIds = new ArrayList<>();

	@BeforeEach
	void cleanAndCreateTwoStoresForOneEmployee() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		jdbc.execute("truncate table stores, employees cascade");
		var employeeId = id(client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Ana\",\"email\":\"ana@example.com\",\"defaultContractedHours\":20}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
		assignmentIds.clear();
		for (var name : new String[] { "Centro", "Norte" }) {
			var storeId = id(client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
					.body("{\"name\":\"" + name + "\"}").exchange().expectStatus().isCreated().expectBody()
					.returnResult().getResponseBodyContent());
			openAllWeek(storeId);
			assignmentIds.add(id(client.post().uri("/api/v1/stores/" + storeId + "/weeks/2026/43/assignments")
					.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employeeId + "\"}")
					.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent()));
		}
	}

	@Test
	void parallelOverlappingCreationsForOneEmployeeYieldExactlyOneShift() throws Exception {
		var start = new CountDownLatch(1);
		var statuses = new ArrayList<Integer>();
		try (var executor = Executors.newFixedThreadPool(PARALLEL_REQUESTS)) {
			var futures = new ArrayList<Future<Integer>>();
			for (int i = 0; i < PARALLEL_REQUESTS; i++) {
				var assignment = assignmentIds.get(i % assignmentIds.size());
				var startHour = 8 + (i % 4);
				futures.add(executor.submit(() -> {
					start.await();
					return client.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
							.body("{\"assignmentId\":\"" + assignment + "\",\"dayOfWeek\":1,\"startTime\":\""
									+ "%02d:00".formatted(startHour) + "\",\"endTime\":\"18:00\"}")
							.exchange().returnResult().getStatus().value();
				}));
			}
			start.countDown();
			for (var future : futures) {
				statuses.add(future.get(30, TimeUnit.SECONDS));
			}
		}

		assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
		assertThat(statuses).filteredOn(status -> status == 409).hasSize(PARALLEL_REQUESTS - 1);
		assertThat(jdbc.queryForObject("select count(*) from shifts", Integer.class)).isEqualTo(1);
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
		return UUID.fromString(matcher.group(1)).toString();
	}

}
