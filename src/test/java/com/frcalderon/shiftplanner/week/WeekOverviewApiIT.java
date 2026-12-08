package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;

import jakarta.persistence.EntityManagerFactory;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class WeekOverviewApiIT {

	private static final String PROBLEM_JSON = "application/problem+json";
	private static final String WEEK_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	private String storeId;

	@BeforeEach
	void cleanAndCreateStore() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		jdbc.execute("truncate table stores, employees cascade");
		storeId = createStore("Centro");
	}

	@Test
	void threeEmployeesWithSplitShiftAndQuarterHoursCheckEveryTotal() {
		putOverride(storeId, 2026, 43, "09:00", "21:00");
		var ana = createAssignment(storeId, "Ana", "ana@example.com", "8", 2026, 43);
		shift(ana, 1, "09:00", "13:00");
		shift(ana, 1, "17:00", "21:00");
		var bea = createAssignment(storeId, "Bea", "bea@example.com", "20", 2026, 43);
		shift(bea, 1, "09:45", "14:00");
		shift(bea, 2, "09:00", "10:30");
		createAssignment(storeId, "Carlos", "carlos@example.com", "12.5", 2026, 43);
		var otherStore = createStore("Norte");
		var otherWeekAndStore = createAssignment(otherStore, "Dani", "dani@example.com", "40", 2026, 43);
		shift(otherWeekAndStore, 3, "09:00", "17:00");
		var otherWeek = createAssignment(storeId, "Eva", "eva@example.com", "40", 2026, 44);
		shift(otherWeek, 3, "09:00", "17:00");

		var body = client.get().uri(WEEK_URI, storeId, 2026, 43).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.storeId").isEqualTo(storeId)
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(43)
				.jsonPath("$.startDate").isEqualTo("2026-10-19")
				.jsonPath("$.endDate").isEqualTo("2026-10-25")
				.jsonPath("$.schedule.source").isEqualTo("OVERRIDE")
				.jsonPath("$.schedule.week").isEqualTo(43)
				.jsonPath("$.schedule.days.length()").isEqualTo(7)
				.jsonPath("$.schedule.days[0].opensAt").isEqualTo("09:00")
				.jsonPath("$.schedule.days[6].closed").isEqualTo(true)
				.jsonPath("$.assignments.length()").isEqualTo(3)
				.jsonPath("$.assignments[0].id").isEqualTo(ana)
				.jsonPath("$.assignments[0].employeeName").isEqualTo("Ana")
				.jsonPath("$.assignments[0].contractedHours").isEqualTo(8.0)
				.jsonPath("$.assignments[0].plannedHours").isEqualTo(8.0)
				.jsonPath("$.assignments[0].difference").isEqualTo(0.0)
				.jsonPath("$.assignments[0].daysWorked").isEqualTo(1)
				.jsonPath("$.assignments[0].daysOff").isEqualTo(6)
				.jsonPath("$.assignments[0].version").isEqualTo(0)
				.jsonPath("$.assignments[0].shifts.length()").isEqualTo(2)
				.jsonPath("$.assignments[0].shifts[0].startTime").isEqualTo("09:00")
				.jsonPath("$.assignments[0].shifts[0].endTime").isEqualTo("13:00")
				.jsonPath("$.assignments[0].shifts[1].startTime").isEqualTo("17:00")
				.jsonPath("$.assignments[1].employeeName").isEqualTo("Bea")
				.jsonPath("$.assignments[1].plannedHours").isEqualTo(5.75)
				.jsonPath("$.assignments[1].difference").isEqualTo(-14.25)
				.jsonPath("$.assignments[1].daysWorked").isEqualTo(2)
				.jsonPath("$.assignments[1].daysOff").isEqualTo(5)
				.jsonPath("$.assignments[1].shifts[0].startTime").isEqualTo("09:45")
				.jsonPath("$.assignments[1].shifts[1].dayOfWeek").isEqualTo(2)
				.jsonPath("$.assignments[2].employeeName").isEqualTo("Carlos")
				.jsonPath("$.assignments[2].plannedHours").isEqualTo(0.0)
				.jsonPath("$.assignments[2].difference").isEqualTo(-12.5)
				.jsonPath("$.assignments[2].daysWorked").isEqualTo(0)
				.jsonPath("$.assignments[2].daysOff").isEqualTo(7)
				.jsonPath("$.assignments[2].shifts.length()").isEqualTo(0)
				.jsonPath("$.totals.days.length()").isEqualTo(7)
				.jsonPath("$.totals.days[0].dayOfWeek").isEqualTo(1)
				.jsonPath("$.totals.days[0].plannedHours").isEqualTo(12.25)
				.jsonPath("$.totals.days[1].plannedHours").isEqualTo(1.5)
				.jsonPath("$.totals.days[2].plannedHours").isEqualTo(0.0)
				.jsonPath("$.totals.days[6].dayOfWeek").isEqualTo(7)
				.jsonPath("$.totals.days[6].plannedHours").isEqualTo(0.0)
				.jsonPath("$.totals.plannedHours").isEqualTo(13.75)
				.jsonPath("$.totals.contractedHours").isEqualTo(40.5)
				.jsonPath("$.totals.difference").isEqualTo(-26.75)
				.jsonPath("$.closed").isEqualTo(false)
				.jsonPath("$.closedAt").isEmpty()
				.jsonPath("$.closedBy").isEmpty()
				.returnResult().getResponseBodyContent();

		assertThat(new String(body)).contains("\"closedAt\":null", "\"closedBy\":null", "\"plannedHours\":0.00",
				"\"plannedHours\":13.75", "\"contractedHours\":40.50", "\"difference\":-26.75");
	}

	@Test
	void weekWithoutAssignmentsReturnsSevenZeroDaysAndZeroTotals() {
		var body = client.get().uri(WEEK_URI, storeId, 2026, 43).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.schedule.source").isEqualTo("DEFAULT")
				.jsonPath("$.assignments.length()").isEqualTo(0)
				.jsonPath("$.totals.days.length()").isEqualTo(7)
				.returnResult().getResponseBodyContent();

		assertThat(new String(body)).contains("\"totals\":{\"days\":[{\"dayOfWeek\":1,\"plannedHours\":0.00}",
				"\"plannedHours\":0.00,\"contractedHours\":0.00,\"difference\":0.00}");
	}

	@Test
	void unknownStoreReturns404() {
		client.get().uri(WEEK_URI, UUID.randomUUID(), 2026, 43).exchange().expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
	}

	@Test
	void invalidIsoWeekReturns400EvenForUnknownStore() {
		client.get().uri(WEEK_URI, UUID.randomUUID(), 2025, 53).exchange().expectStatus().isBadRequest()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON).expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
	}

	@Test
	void missingTokenReturns401() {
		client.mutate().defaultHeaders(headers -> headers.remove("Authorization")).build().get()
				.uri(WEEK_URI, storeId, 2026, 43).exchange().expectStatus().isUnauthorized();
	}

	@Test
	void numberOfStatementsDoesNotGrowWithTheNumberOfAssignments() {
		for (int i = 0; i < 3; i++) {
			var assignment = createAssignment(storeId, "Emp" + i, "emp" + i + "@example.com", "10", 2026, 43);
			shift(assignment, 1, "09:00", "13:00");
			shift(assignment, 2, "09:00", "13:00");
		}
		var withThree = statementsOf(() -> client.get().uri(WEEK_URI, storeId, 2026, 43).exchange().expectStatus()
				.isOk().expectBody().jsonPath("$.assignments.length()").isEqualTo(3));

		for (int i = 3; i < 10; i++) {
			var assignment = createAssignment(storeId, "Emp" + i, "emp" + i + "@example.com", "10", 2026, 43);
			shift(assignment, 1, "09:00", "13:00");
			shift(assignment, 2, "09:00", "13:00");
		}
		var withTen = statementsOf(() -> client.get().uri(WEEK_URI, storeId, 2026, 43).exchange().expectStatus()
				.isOk().expectBody().jsonPath("$.assignments.length()").isEqualTo(10));

		assertThat(withThree).isPositive();
		assertThat(withTen).isEqualTo(withThree);
	}

	@Test
	void publicationStateAndPendingChangesFollowThePublication() {
		var ana = createAssignment(storeId, "Ana", "ana@example.com", "8", 2099, 10);
		var anaShift = shift(ana, 1, "09:00", "13:00");
		var bea = createAssignment(storeId, "Bea", "bea@example.com", "8", 2099, 10);
		var marta = createAssignment(storeId, "Marta", "marta@example.com", "8", 2099, 10);
		var martaEmployee = jdbc.queryForObject("select employee_id::text from weekly_assignments where id = ?::uuid",
				String.class, marta);

		client.get().uri(WEEK_URI, storeId, 2099, 10).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.published").isEqualTo(false)
				.jsonPath("$.publishedAt").isEmpty()
				.jsonPath("$.publishedBy").isEmpty()
				.jsonPath("$.changedSincePublication").isEqualTo(false)
				.jsonPath("$.removedEmployees.length()").isEqualTo(0)
				.jsonPath("$.assignments[0].changedSincePublication").isEqualTo(false);

		publish();

		client.get().uri(WEEK_URI, storeId, 2099, 10).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.published").isEqualTo(true)
				.jsonPath("$.publishedAt").isNotEmpty()
				.jsonPath("$.publishedBy").isEqualTo(TestTokens.ADMIN_USERNAME)
				.jsonPath("$.changedSincePublication").isEqualTo(false)
				.jsonPath("$.removedEmployees.length()").isEqualTo(0)
				.jsonPath("$.assignments[0].changedSincePublication").isEqualTo(false)
				.jsonPath("$.assignments[1].changedSincePublication").isEqualTo(false);

		jdbc.update("update shifts set start_time = '10:00' where id = ?::uuid", anaShift);
		jdbc.update("delete from weekly_assignments where id = ?::uuid", marta);
		var carla = createAssignment(storeId, "Carla", "carla@example.com", "8", 2099, 10);

		client.get().uri(WEEK_URI, storeId, 2099, 10).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.changedSincePublication").isEqualTo(true)
				.jsonPath("$.assignments.length()").isEqualTo(3)
				.jsonPath("$.assignments[0].id").isEqualTo(ana)
				.jsonPath("$.assignments[0].changedSincePublication").isEqualTo(true)
				.jsonPath("$.assignments[1].id").isEqualTo(bea)
				.jsonPath("$.assignments[1].changedSincePublication").isEqualTo(false)
				.jsonPath("$.assignments[2].id").isEqualTo(carla)
				.jsonPath("$.assignments[2].changedSincePublication").isEqualTo(true)
				.jsonPath("$.removedEmployees.length()").isEqualTo(1)
				.jsonPath("$.removedEmployees[0].employeeId").isEqualTo(martaEmployee)
				.jsonPath("$.removedEmployees[0].employeeName").isEqualTo("Marta");

		publish();

		client.get().uri(WEEK_URI, storeId, 2099, 10).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.published").isEqualTo(true)
				.jsonPath("$.changedSincePublication").isEqualTo(false)
				.jsonPath("$.removedEmployees.length()").isEqualTo(0)
				.jsonPath("$.assignments[0].changedSincePublication").isEqualTo(false)
				.jsonPath("$.assignments[1].changedSincePublication").isEqualTo(false)
				.jsonPath("$.assignments[2].changedSincePublication").isEqualTo(false);
	}

	@Test
	void numberOfStatementsStaysConstantWithPublicationAndRemovedEmployees() {
		var removed = createAssignment(storeId, "Removed", "removed@example.com", "10", 2099, 10);
		for (int i = 0; i < 3; i++) {
			var assignment = createAssignment(storeId, "Emp" + i, "emp" + i + "@example.com", "10", 2099, 10);
			shift(assignment, 1, "09:00", "13:00");
		}
		publish();
		jdbc.update("delete from weekly_assignments where id = ?::uuid", removed);
		var withThree = statementsOf(() -> client.get().uri(WEEK_URI, storeId, 2099, 10).exchange().expectStatus()
				.isOk().expectBody().jsonPath("$.assignments.length()").isEqualTo(3)
				.jsonPath("$.removedEmployees.length()").isEqualTo(1));

		for (int i = 3; i < 10; i++) {
			var assignment = createAssignment(storeId, "Emp" + i, "emp" + i + "@example.com", "10", 2099, 10);
			shift(assignment, 1, "09:00", "13:00");
		}
		var withTen = statementsOf(() -> client.get().uri(WEEK_URI, storeId, 2099, 10).exchange().expectStatus()
				.isOk().expectBody().jsonPath("$.assignments.length()").isEqualTo(10)
				.jsonPath("$.removedEmployees.length()").isEqualTo(1));

		assertThat(withThree).isPositive();
		assertThat(withTen).isEqualTo(withThree);
	}

	private void publish() {
		client.post().uri(WEEK_URI + "/publish", storeId, 2099, 10).exchange().expectStatus().isCreated();
	}

	private long statementsOf(Runnable request) {
		var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.clear();
		request.run();
		return statistics.getPrepareStatementCount();
	}

	private String createStore(String name) {
		var store = id(client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		var days = IntStream.rangeClosed(1, 7).mapToObj(d -> ("{\"dayOfWeek\":%d,\"closed\":false,"
				+ "\"opensAt\":\"00:00\",\"closesAt\":\"23:45\"}").formatted(d)).collect(Collectors.joining(","));
		client.put().uri("/api/v1/stores/{id}/default-hours", store).contentType(MediaType.APPLICATION_JSON)
				.body("{\"days\":[" + days + "]}").exchange().expectStatus().isOk();
		return store;
	}

	private void putOverride(String store, int year, int week, String opensAt, String closesAt) {
		var days = IntStream.rangeClosed(1, 7).mapToObj(d -> d == 7
				? "{\"dayOfWeek\":7,\"closed\":true}"
				: "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"%s\",\"closesAt\":\"%s\"}".formatted(d, opensAt,
						closesAt))
				.collect(Collectors.joining(","));
		client.put().uri("/api/v1/stores/{id}/schedules/{y}/{w}", store, year, week)
				.contentType(MediaType.APPLICATION_JSON).body("{\"days\":[" + days + "]}").exchange().expectStatus()
				.isOk();
	}

	private String createAssignment(String store, String name, String email, String contractedHours, int year,
			int week) {
		var employee = id(client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"defaultContractedHours\":10}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
		return id(client.post().uri("/api/v1/stores/" + store + "/weeks/" + year + "/" + week + "/assignments")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"employeeId\":\"" + employee + "\",\"contractedHours\":" + contractedHours + "}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
	}

	private String shift(String assignment, int day, String start, String end) {
		return id(client.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body("{\"assignmentId\":\"" + assignment + "\",\"dayOfWeek\":" + day + ",\"startTime\":\"" + start
						+ "\",\"endTime\":\"" + end + "\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
	}

	private static String id(byte[] body) {
		var matcher = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

}
