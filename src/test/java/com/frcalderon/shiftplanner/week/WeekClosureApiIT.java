package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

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
class WeekClosureApiIT {

	private static final String PROBLEM_JSON = "application/problem+json";
	private static final String CLOSE_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/close";
	private static final String WEEK_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	private WeekFixtures fixtures;
	private String storeId;

	@BeforeEach
	void cleanAndCreateStore() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		fixtures = new WeekFixtures(client);
		jdbc.execute("truncate table stores, employees cascade");
		storeId = fixtures.store("Centro");
	}

	@Test
	void closingConsolidatesSurplusDeficitAndExactDifferences() {
		var plan = fixtures.threeEmployees(storeId, 2026, 43);
		var otherStore = fixtures.store("Norte");
		var other = fixtures.assignment(otherStore, "Dani", "40", 2026, 43);

		var body = client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isCreated()
				.expectHeader().doesNotExist("Location").expectBody()
				.jsonPath("$.storeId").isEqualTo(storeId)
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(43)
				.jsonPath("$.closedBy").isEqualTo("admin")
				.jsonPath("$.closedAt").isNotEmpty()
				.jsonPath("$.movements.length()").isEqualTo(2)
				.jsonPath("$.movements[?(@.employeeId=='" + plan[0].employeeId() + "')].hours").isEqualTo(4.0)
				.jsonPath("$.movements[?(@.employeeId=='" + plan[1].employeeId() + "')].hours").isEqualTo(-5.75)
				.jsonPath("$.movements[0].type").isEqualTo("WEEK_CLOSURE")
				.jsonPath("$.movements[0].year").isEqualTo(2026)
				.jsonPath("$.movements[0].weekNumber").isEqualTo(43)
				.jsonPath("$.movements[0].storeId").isEqualTo(storeId)
				.jsonPath("$.movements[0].reason").isEqualTo("Week closure 2026-W43")
				.jsonPath("$.movements[0].createdBy").isEqualTo("admin")
				.returnResult().getResponseBodyContent();
		assertThat(new String(body)).contains("\"hours\":4.00", "\"hours\":-5.75");

		assertBalance(plan[0].employeeId(), 4.0);
		assertBalance(plan[1].employeeId(), -5.75);
		assertBalance(plan[2].employeeId(), 0.0);
		assertBalance(other.employeeId(), 0.0);
		client.get().uri("/api/v1/employees/{id}/balance/movements", plan[0].employeeId()).exchange().expectStatus()
				.isOk().expectBody()
				.jsonPath("$.page.totalElements").isEqualTo(1)
				.jsonPath("$.content[0].type").isEqualTo("WEEK_CLOSURE")
				.jsonPath("$.content[0].hours").isEqualTo(4.0)
				.jsonPath("$.content[0].createdBy").isEqualTo("admin");
		client.get().uri("/api/v1/employees/{id}/balance/movements", plan[2].employeeId()).exchange().expectStatus()
				.isOk().expectBody().jsonPath("$.page.totalElements").isEqualTo(0);
	}

	@Test
	void anAssignmentWithoutShiftsConsolidatesItsWholeContractedHoursAsDeficit() {
		var dani = fixtures.assignment(storeId, "Dani", "6.5", 2026, 43);

		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isCreated().expectBody()
				.jsonPath("$.movements.length()").isEqualTo(1)
				.jsonPath("$.movements[0].hours").isEqualTo(-6.5);

		assertBalance(dani.employeeId(), -6.5);
	}

	@Test
	void weekWithoutAssignmentsClosesWithNoMovements() {
		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isCreated().expectBody()
				.jsonPath("$.movements.length()").isEqualTo(0);

		client.get().uri(WEEK_URI, storeId, 2026, 43).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.closed").isEqualTo(true);
	}

	@Test
	void overviewShowsTheClosureWithTheUserWhoClosed() {
		fixtures.threeEmployees(storeId, 2026, 43);
		client.get().uri(WEEK_URI, storeId, 2026, 43).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.closed").isEqualTo(false)
				.jsonPath("$.closedAt").isEmpty()
				.jsonPath("$.closedBy").isEmpty();

		var closer = client.mutate().defaultHeaders(TestTokens.bearer(tokens.withRoles("laura", UUID.randomUUID().toString(), "MANAGER")))
				.build();
		var closedAt = closer.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isCreated()
				.expectBody().jsonPath("$.closedBy").isEqualTo("laura").returnResult().getResponseBodyContent();

		var overview = client.get().uri(WEEK_URI, storeId, 2026, 43).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.closed").isEqualTo(true)
				.jsonPath("$.closedBy").isEqualTo("laura")
				.jsonPath("$.closedAt").isNotEmpty()
				.returnResult().getResponseBodyContent();
		assertThat(timestamp(new String(overview))).isEqualTo(timestamp(new String(closedAt)));
		client.get().uri(WEEK_URI, storeId, 2026, 44).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.closed").isEqualTo(false);
	}

	@Test
	void closingTwiceReturns409WithoutDuplicatingMovements() {
		var plan = fixtures.threeEmployees(storeId, 2026, 43);
		fixtures.close(storeId, 2026, 43);

		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON).expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_ALREADY_CLOSED")
				.jsonPath("$.storeId").isEqualTo(storeId)
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(43);

		assertBalance(plan[0].employeeId(), 4.0);
		assertThat(count("balance_movements")).isEqualTo(2);
		assertThat(count("week_closures")).isEqualTo(1);
	}

	@Test
	void anotherWeekAndAnotherStoreCanStillBeClosed() {
		fixtures.threeEmployees(storeId, 2026, 43);
		fixtures.close(storeId, 2026, 43);
		var otherStore = fixtures.store("Norte");

		fixtures.close(storeId, 2026, 44);
		fixtures.close(otherStore, 2026, 43);

		assertThat(count("week_closures")).isEqualTo(3);
	}

	@Test
	void weekThatHasNotEndedReturns409AndChangesNothing() {
		var plan = fixtures.threeEmployees(storeId, 2026, 50);

		client.post().uri(CLOSE_URI, storeId, 2026, 50).exchange().expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON).expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_NOT_ENDED")
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(50);
		client.post().uri(CLOSE_URI, storeId, 2027, 3).exchange().expectStatus().isEqualTo(409);

		assertBalance(plan[0].employeeId(), 0.0);
		assertThat(count("balance_movements")).isZero();
		assertThat(count("week_closures")).isZero();
	}

	@Test
	void weekThatEndedYesterdayCanBeClosed() {
		// the fixed clock is Monday 2026-12-07 10:00: week 49 ended on Sunday the 6th
		client.post().uri(CLOSE_URI, storeId, 2026, 49).exchange().expectStatus().isCreated();
	}

	@Test
	void unknownStoreReturns404() {
		client.post().uri(CLOSE_URI, UUID.randomUUID(), 2026, 43).exchange().expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
	}

	@Test
	void invalidIsoWeekReturns400EvenForUnknownStore() {
		client.post().uri(CLOSE_URI, UUID.randomUUID(), 2025, 53).exchange().expectStatus().isBadRequest()
				.expectBody().jsonPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
	}

	@Test
	void missingTokenReturns401() {
		client.mutate().defaultHeaders(headers -> headers.remove("Authorization")).build().post()
				.uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isUnauthorized();
		assertThat(count("week_closures")).isZero();
	}

	private void assertBalance(String employeeId, double expected) {
		client.get().uri("/api/v1/employees/{id}", employeeId).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.currentBalance").isEqualTo(expected);
	}

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

	private static String timestamp(String json) {
		var matcher = java.util.regex.Pattern.compile("\"closedAt\":\"([^\"]+)\"").matcher(json);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

}
