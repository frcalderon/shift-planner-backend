package com.frcalderon.shiftplanner.planning;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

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
class AssignmentApiIT {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private JdbcTemplate jdbc;

	private String storeId;
	private String employeeId;

	@BeforeEach
	void cleanAndCreateParents() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		jdbc.execute("truncate table stores, employees cascade");
		storeId = createStore("Centro");
		employeeId = createEmployee("Ana", "ana@example.com", "37.5");
	}

	private String weekUri(String store, int year, int week) {
		return "/api/v1/stores/" + store + "/weeks/" + year + "/" + week + "/assignments";
	}

	@Test
	void fullLifecycle() {
		var created = postAssignment(storeId, 2026, 43, employeeId, "30").expectStatus().isCreated()
				.expectHeader().doesNotExist("Location")
				.expectBody()
				.jsonPath("$.storeId").isEqualTo(storeId)
				.jsonPath("$.employeeId").isEqualTo(employeeId)
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(43)
				.jsonPath("$.version").isEqualTo(0)
				.jsonPath("$.createdBy").isEqualTo(TestTokens.ADMIN_USERNAME)
				.returnResult().getResponseBodyContent();
		assertThat(new String(created)).contains("\"contractedHours\":30.00");
		var id = field(created, "id");
		assertThat(UUID.fromString(id).version()).isEqualTo(7);

		client.get().uri(weekUri(storeId, 2026, 43)).exchange().expectStatus().isOk()
				.expectBody()
				.jsonPath("$.items.length()").isEqualTo(1)
				.jsonPath("$.items[0].id").isEqualTo(id)
				.jsonPath("$.items[0].employeeName").isEqualTo("Ana")
				.jsonPath("$.items[0].year").isEqualTo(2026)
				.jsonPath("$.items[0].week").isEqualTo(43)
				.jsonPath("$.items[0].version").isEqualTo(0);

		put(id, "0", "24.25").expectStatus().isOk().expectBody()
				.jsonPath("$.contractedHours").isEqualTo(24.25)
				.jsonPath("$.version").isEqualTo(1);
		put(id, "0", "10").expectStatus().isEqualTo(412).expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);

		delete(id, "0").expectStatus().isEqualTo(412);
		delete(id, "1").expectStatus().isNoContent();
		client.get().uri(weekUri(storeId, 2026, 43)).exchange().expectBody().jsonPath("$.items.length()").isEqualTo(0);
		delete(id, "1").expectStatus().isNotFound();
		put(id, "1", "10").expectStatus().isNotFound();
	}

	@Test
	void contractedHoursDefaultToTheEmployeeDefault() {
		var body = postAssignment(storeId, 2026, 43, employeeId, null).expectStatus().isCreated()
				.expectBody().returnResult().getResponseBodyContent();

		assertThat(new String(body)).contains("\"contractedHours\":37.50");
	}

	@Test
	void duplicateReturns409ButOtherWeeksStoresAndEmployeesAreFine() {
		postAssignment(storeId, 2026, 43, employeeId, null).expectStatus().isCreated();

		postAssignment(storeId, 2026, 43, employeeId, "10").expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody()
				.jsonPath("$.code").isEqualTo("EMPLOYEE_ALREADY_ASSIGNED")
				.jsonPath("$.employeeId").isEqualTo(employeeId);

		postAssignment(storeId, 2026, 44, employeeId, null).expectStatus().isCreated();
		postAssignment(createStore("Norte"), 2026, 43, employeeId, null).expectStatus().isCreated();
		postAssignment(storeId, 2026, 43, createEmployee("Bea", "bea@example.com", "20"), null)
				.expectStatus().isCreated();
	}

	@Test
	void concurrentCreatesOfTheSameAssignmentYieldOneCreatedAndNeverA500() throws Exception {
		int attempts = 8;
		var start = new CountDownLatch(1);
		try (ExecutorService pool = Executors.newFixedThreadPool(attempts)) {
			List<Future<Integer>> futures = new ArrayList<>();
			for (int i = 0; i < attempts; i++) {
				Callable<Integer> call = () -> {
					start.await();
					return postAssignment(storeId, 2026, 43, employeeId, null).returnResult().getStatus().value();
				};
				futures.add(pool.submit(call));
			}
			start.countDown();
			List<Integer> statuses = new ArrayList<>();
			for (var future : futures) {
				statuses.add(future.get());
			}

			assertThat(statuses).containsOnly(201, 409);
			assertThat(statuses.stream().filter(status -> status == 201).count()).isEqualTo(1);
		}
		assertThat(jdbc.queryForObject("select count(*) from weekly_assignments", Integer.class)).isEqualTo(1);
	}

	@Test
	void unknownStoreOrEmployeeReturns404() {
		postAssignment(UUID.randomUUID().toString(), 2026, 43, employeeId, null).expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		postAssignment(storeId, 2026, 43, UUID.randomUUID().toString(), null).expectStatus().isNotFound();
		client.get().uri(weekUri(UUID.randomUUID().toString(), 2026, 43)).exchange().expectStatus().isNotFound();
	}

	@Test
	void invalidIsoWeekReturns400EvenWithUnknownStore() {
		var unknownStore = UUID.randomUUID().toString();

		postAssignment(unknownStore, 2025, 53, employeeId, null).expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		client.get().uri(weekUri(unknownStore, 2026, 54)).exchange().expectStatus().isBadRequest();
		postAssignment(storeId, 2026, 53, employeeId, null).expectStatus().isCreated();
	}

	@Test
	void hoursValidationReturns400() {
		postAssignment(storeId, 2026, 43, employeeId, "-1").expectStatus().isBadRequest();
		postAssignment(storeId, 2026, 43, employeeId, "168.01").expectStatus().isBadRequest();
		postAssignment(storeId, 2026, 43, employeeId, "1.234").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("contractedHours")
				.jsonPath("$.errors[0].code").isEqualTo("Scale");
		client.post().uri(weekUri(storeId, 2026, 43)).contentType(MediaType.APPLICATION_JSON).body("{}").exchange()
				.expectStatus().isBadRequest().expectBody().jsonPath("$.errors[0].field").isEqualTo("employeeId");
		postAssignment(storeId, 2026, 43, employeeId, "168").expectStatus().isCreated();
	}

	@Test
	void putAndDeleteRequireAValidIfMatch() {
		var id = createAssignment("20");

		client.put().uri("/api/v1/assignments/" + id).contentType(MediaType.APPLICATION_JSON)
				.body("{\"contractedHours\":10}").exchange().expectStatus().isEqualTo(428)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		client.delete().uri("/api/v1/assignments/" + id).exchange().expectStatus().isEqualTo(428);
		put(id, "abc", "10").expectStatus().isBadRequest();
		delete(id, "-1").expectStatus().isBadRequest();
		put(id, "0", "169").expectStatus().isBadRequest();
		put(id, "0", "1.234").expectStatus().isBadRequest();
		client.get().uri(weekUri(storeId, 2026, 43)).exchange().expectBody()
				.jsonPath("$.items[0].contractedHours").isEqualTo(20)
				.jsonPath("$.items[0].version").isEqualTo(0);
	}

	@Test
	void listIsOrderedByEmployeeNameThenId() {
		for (var name : new String[] { "Zoe", "Ana", "Mia" }) {
			postAssignment(storeId, 2026, 43, createEmployee(name, name + "-list@example.com", "10"), null)
					.expectStatus().isCreated();
		}
		var sameName = createEmployee("Ana", "ana2@example.com", "10");
		postAssignment(storeId, 2026, 43, sameName, null).expectStatus().isCreated();

		var body = client.get().uri(weekUri(storeId, 2026, 43)).exchange().expectStatus().isOk()
				.expectBody(String.class).returnResult().getResponseBody();
		var names = Pattern.compile("\"employeeName\":\"([^\"]+)\"").matcher(body).results()
				.map(m -> m.group(1)).toList();
		assertThat(names).containsExactly("Ana", "Ana", "Mia", "Zoe");
	}

	@Test
	void employeeWithAssignmentsCannotBeDeletedUntilTheyAreRemoved() {
		var assignmentId = createAssignment("20");
		var employee = "/api/v1/employees/" + employeeId;

		client.delete().uri(employee).header("If-Match", "0").exchange().expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody()
				.jsonPath("$.code").isEqualTo("EMPLOYEE_HAS_ASSIGNMENTS")
				.jsonPath("$.id").isEqualTo(employeeId);
		client.get().uri(employee).exchange().expectStatus().isOk();

		delete(assignmentId, "0").expectStatus().isNoContent();
		client.delete().uri(employee).header("If-Match", "0").exchange().expectStatus().isNoContent();
	}

	@Test
	void storeWithAssignmentsCannotBeDeletedAndKeepsItsSchedules() {
		createAssignment("20");
		client.put().uri("/api/v1/stores/" + storeId + "/default-hours").contentType(MediaType.APPLICATION_JSON)
				.body(allClosedDays()).exchange().expectStatus().isOk();
		var store = "/api/v1/stores/" + storeId;

		client.delete().uri(store).header("If-Match", "0").exchange().expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody()
				.jsonPath("$.code").isEqualTo("STORE_HAS_ASSIGNMENTS")
				.jsonPath("$.id").isEqualTo(storeId);
		client.get().uri(store).exchange().expectStatus().isOk();
		assertThat(jdbc.queryForObject("select count(*) from store_default_hours where store_id = ?::uuid",
				Integer.class, storeId)).isEqualTo(7);
	}

	@Test
	void storeWithoutAssignmentsIsDeletedWithItsSchedules() {
		client.put().uri("/api/v1/stores/" + storeId + "/default-hours").contentType(MediaType.APPLICATION_JSON)
				.body(allClosedDays()).exchange().expectStatus().isOk();

		client.delete().uri("/api/v1/stores/" + storeId).header("If-Match", "0").exchange().expectStatus()
				.isNoContent();

		assertThat(jdbc.queryForObject("select count(*) from store_default_hours", Integer.class)).isZero();
	}

	private static String allClosedDays() {
		var days = new StringBuilder("{\"days\":[");
		for (int d = 1; d <= 7; d++) {
			days.append(d > 1 ? "," : "").append("{\"dayOfWeek\":").append(d).append(",\"closed\":true}");
		}
		return days.append("]}").toString();
	}

	private String createStore(String name) {
		var body = client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\"}").exchange().expectStatus().isCreated()
				.expectBody().returnResult().getResponseBodyContent();
		return field(body, "id");
	}

	private String createEmployee(String name, String email, String hours) {
		var body = client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"defaultContractedHours\":" + hours + "}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent();
		return field(body, "id");
	}

	private String createAssignment(String hours) {
		var body = postAssignment(storeId, 2026, 43, employeeId, hours).expectStatus().isCreated()
				.expectBody().returnResult().getResponseBodyContent();
		return field(body, "id");
	}

	private RestTestClient.ResponseSpec postAssignment(String store, int year, int week, String employee,
			String hours) {
		var json = "{\"employeeId\":\"" + employee + "\""
				+ (hours == null ? "" : ",\"contractedHours\":" + hours) + "}";
		return client.post().uri(URI.create(weekUri(store, year, week))).contentType(MediaType.APPLICATION_JSON)
				.body(json).exchange();
	}

	private RestTestClient.ResponseSpec put(String id, String ifMatch, String hours) {
		return client.put().uri("/api/v1/assignments/" + id).header("If-Match", ifMatch)
				.contentType(MediaType.APPLICATION_JSON).body("{\"contractedHours\":" + hours + "}").exchange();
	}

	private RestTestClient.ResponseSpec delete(String id, String ifMatch) {
		return client.delete().uri("/api/v1/assignments/" + id).header("If-Match", ifMatch).exchange();
	}

	private static String field(byte[] body, String field) {
		var matcher = Pattern.compile("\"" + field + "\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

}
