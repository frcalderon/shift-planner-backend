package com.frcalderon.shiftplanner.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.URI;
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
import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class EmployeeApiIT {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ApplyBalanceMovementUseCase applyMovement;

	@BeforeEach
	void authenticateAsAdmin() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
	}

	@BeforeEach
	void cleanEmployees() {
		jdbc.execute("truncate table employees cascade");
	}

	@Test
	void fullLifecycle() {
		var created = post("Ana", "ana@example.com", "37.5").expectStatus().isCreated()
				.expectHeader().doesNotExist("Location")
				.expectBody()
				.jsonPath("$.name").isEqualTo("Ana")
				.jsonPath("$.email").isEqualTo("ana@example.com")
				.jsonPath("$.version").isEqualTo(0)
				.returnResult();
		var body = new String(created.getResponseBodyContent());
		assertThat(body).contains("\"defaultContractedHours\":37.50");
		var id = UUID.fromString(field(created.getResponseBodyContent(), "id"));
		assertThat(id.version()).isEqualTo(7);
		var location = URI.create("/api/v1/employees/" + id);

		client.get().uri(location).exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.defaultContractedHours").isEqualTo(37.5)
				.jsonPath("$.createdBy").isEqualTo(TestTokens.ADMIN_USERNAME)
				.jsonPath("$.updatedBy").isEqualTo(TestTokens.ADMIN_USERNAME);

		put(location, "0", "Ana B", "ana@example.com", "40").expectStatus().isOk()
				.expectBody().jsonPath("$.name").isEqualTo("Ana B")
				.jsonPath("$.version").isEqualTo(1);

		put(location, "0", "Ana C", "ana@example.com", "40").expectStatus().isEqualTo(412)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);

		delete(location, "1").expectStatus().isNoContent();
		client.get().uri(location).exchange().expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		delete(location, "1").expectStatus().isNotFound();
	}

	@Test
	void currentBalanceIsReadOnlyAndIndependentOfPutAndVersion() {
		var location = create("Ana", "ana@example.com", "10");
		var id = UUID.fromString(location.getPath().substring(location.getPath().lastIndexOf('/') + 1));
		client.get().uri(location).exchange().expectBody().jsonPath("$.currentBalance").isEqualTo(0);
		assertThat(new String(client.get().uri(location).exchange().expectBody().returnResult()
				.getResponseBodyContent())).contains("\"currentBalance\":0.00");

		applyMovement.apply(new BalanceMovement(null, id, new BigDecimal("2.5"), BalanceMovementType.MANUAL_ADJUSTMENT,
				"Correction", null, null, null, null, null));

		client.get().uri(location).exchange().expectBody().jsonPath("$.currentBalance").isEqualTo(2.5)
				.jsonPath("$.version").isEqualTo(0);
		client.put().uri(location).header("If-Match", "0").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Ana B\",\"email\":\"ana@example.com\",\"defaultContractedHours\":10,"
						+ "\"currentBalance\":99}")
				.exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.currentBalance").isEqualTo(2.5).jsonPath("$.version").isEqualTo(1);
		client.get().uri(location).exchange().expectBody().jsonPath("$.currentBalance").isEqualTo(2.5);
	}

	@Test
	void deletingAnEmployeeWithBalanceMovementsReturns409() {
		var location = create("Ana", "ana@example.com", "10");
		var id = UUID.fromString(location.getPath().substring(location.getPath().lastIndexOf('/') + 1));
		applyMovement.apply(new BalanceMovement(null, id, BigDecimal.ONE, BalanceMovementType.MANUAL_ADJUSTMENT,
				"Correction", null, null, null, null, null));

		delete(location, "0").expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody().jsonPath("$.code").isEqualTo("EMPLOYEE_HAS_BALANCE_MOVEMENTS")
				.jsonPath("$.employeeId").isEqualTo(id.toString());
		client.get().uri(location).exchange().expectStatus().isOk();
	}

	@Test
	void hoursAreRenderedWithTwoDecimals() {
		var location = create("Ana", "ana@example.com", "10");

		var result = client.get().uri(location).exchange().expectStatus().isOk()
				.expectBody().returnResult();

		assertThat(new String(result.getResponseBodyContent())).contains("\"defaultContractedHours\":10.00");
	}

	@Test
	void listIsPagedAndSortedByName() {
		create("PageIT C", "c@example.com", "1");
		create("PageIT A", "a@example.com", "1");
		create("PageIT B", "b@example.com", "1");

		client.get().uri("/api/v1/employees?size=2").exchange().expectStatus().isOk()
				.expectBody()
				.jsonPath("$.content.length()").isEqualTo(2)
				.jsonPath("$.content[0].name").isEqualTo("PageIT A")
				.jsonPath("$.content[1].name").isEqualTo("PageIT B")
				.jsonPath("$.page.totalElements").isEqualTo(3)
				.jsonPath("$.page.totalPages").isEqualTo(2);
		client.get().uri("/api/v1/employees?size=2&page=1").exchange().expectStatus().isOk()
				.expectBody()
				.jsonPath("$.content.length()").isEqualTo(1)
				.jsonPath("$.content[0].name").isEqualTo("PageIT C");
	}

	@Test
	void listWithEqualNamesIsOrderedById() {
		for (int i = 0; i < 5; i++) {
			create("Same", "same" + i + "@example.com", "1");
		}

		var body = client.get().uri("/api/v1/employees").exchange().expectStatus().isOk()
				.expectBody(String.class).returnResult().getResponseBody();
		var ids = Pattern.compile("\"id\":\"([0-9a-f-]{36})\"").matcher(body).results()
				.map(match -> match.group(1)).toList();
		assertThat(ids).hasSize(5).isSorted();
	}

	@Test
	void validationErrorsAreReportedPerField() {
		client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).body("{}").exchange()
				.expectStatus().isBadRequest()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody().jsonPath("$.errors.length()").isEqualTo(3);

		post(" ", "ana@example.com", "1").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("name").jsonPath("$.errors[0].code").isEqualTo("Blank");
		post("Ana", "not-an-email", "1").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("email");
		post("Ana", "ana@example", "1").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("email").jsonPath("$.errors[0].code").isEqualTo("InvalidFormat");
		post("Ana", "ana@example.com", "-1").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("defaultContractedHours");
		post("Ana", "ana@example.com", "168.01").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("defaultContractedHours");
		post("Ana", "ana@example.com", "1.234").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("defaultContractedHours")
				.jsonPath("$.errors[0].code").isEqualTo("Scale");
		post("a\\u0000b", "ana@example.com", "1").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidCharacter");
		post("Ana", "ana@example.com", "168").expectStatus().isCreated();
		post("Bea", "bea@example.com", "0").expectStatus().isCreated();
	}

	@Test
	void duplicateEmailIgnoringCaseIsRejectedOnCreate() {
		create("Ana", "Ana@Example.com", "40");

		post("Other", "ana@example.COM", "10").expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody()
				.jsonPath("$.code").isEqualTo("EMPLOYEE_EMAIL_TAKEN")
				.jsonPath("$.email").isEqualTo("ana@example.COM");
	}

	@Test
	void duplicateEmailIsRejectedOnUpdateButOwnEmailIsAllowed() {
		var ana = create("Ana", "ana@example.com", "40");
		var bea = create("Bea", "bea@example.com", "40");

		put(bea, "0", "Bea", "ANA@example.com", "40").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("EMPLOYEE_EMAIL_TAKEN");
		put(ana, "0", "Ana", "ana@example.com", "30").expectStatus().isOk();
		put(ana, "1", "Ana", "ANA@example.com", "30").expectStatus().isOk()
				.expectBody().jsonPath("$.email").isEqualTo("ANA@example.com");
		client.get().uri(bea).exchange().expectBody().jsonPath("$.email").isEqualTo("bea@example.com")
				.jsonPath("$.version").isEqualTo(0);
	}

	@Test
	void concurrentCreatesWithTheSameEmailYieldOneCreatedAndNeverA500() throws Exception {
		int attempts = 8;
		var start = new CountDownLatch(1);
		try (ExecutorService pool = Executors.newFixedThreadPool(attempts)) {
			List<Future<Integer>> futures = new java.util.ArrayList<>();
			for (int i = 0; i < attempts; i++) {
				String email = i % 2 == 0 ? "race@example.com" : "RACE@example.com";
				Callable<Integer> call = () -> {
					start.await();
					return post("Racer", email, "10").returnResult().getStatus().value();
				};
				futures.add(pool.submit(call));
			}
			start.countDown();
			List<Integer> statuses = new java.util.ArrayList<>();
			for (var future : futures) {
				statuses.add(future.get());
			}

			assertThat(statuses).containsOnly(201, 409);
			assertThat(statuses.stream().filter(status -> status == 201).count()).isEqualTo(1);
		}
		assertThat(jdbc.queryForObject("select count(*) from employees", Integer.class)).isEqualTo(1);
	}

	@Test
	void putAndDeleteRequireIfMatch() {
		var location = create("Ana", "ana@example.com", "40");

		client.put().uri(location).contentType(MediaType.APPLICATION_JSON)
				.body(json("Ana B", "ana@example.com", "40")).exchange()
				.expectStatus().isEqualTo(428).expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		client.delete().uri(location).exchange()
				.expectStatus().isEqualTo(428).expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		client.get().uri(location).exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.name").isEqualTo("Ana");
	}

	@Test
	void staleIfMatchReturns412AndKeepsTheEmployee() {
		var location = create("Ana", "ana@example.com", "40");
		put(location, "0", "Ana B", "ana@example.com", "40").expectStatus().isOk();

		put(location, "0", "Ana C", "ana@example.com", "40").expectStatus().isEqualTo(412);
		delete(location, "0").expectStatus().isEqualTo(412)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		client.get().uri(location).exchange().expectBody().jsonPath("$.name").isEqualTo("Ana B")
				.jsonPath("$.version").isEqualTo(1);
	}

	@Test
	void nonNumericIfMatchReturns400() {
		var location = create("Ana", "ana@example.com", "40");

		for (var value : new String[] { "\"0\"", "*", "abc", "-1", "1.5" }) {
			put(location, value, "Ana B", "ana@example.com", "40").expectStatus().isBadRequest();
			delete(location, value).expectStatus().isBadRequest();
		}
		client.get().uri(location).exchange().expectBody().jsonPath("$.name").isEqualTo("Ana");
	}

	@Test
	void unknownEmployeeReturns404() {
		var unknown = URI.create("/api/v1/employees/" + UUID.randomUUID());

		client.get().uri(unknown).exchange().expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		put(unknown, "0", "Ana", "ana@example.com", "40").expectStatus().isNotFound();
		delete(unknown, "0").expectStatus().isNotFound();
	}

	private static String field(byte[] body, String field) {
		var matcher = Pattern.compile("\"" + field + "\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

	private static String json(String name, String email, String hours) {
		return "{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"defaultContractedHours\":" + hours + "}";
	}

	private RestTestClient.ResponseSpec post(String name, String email, String hours) {
		return client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body(json(name, email, hours)).exchange();
	}

	private URI create(String name, String email, String hours) {
		var body = post(name, email, hours).expectStatus().isCreated()
				.expectBody().returnResult().getResponseBodyContent();
		return URI.create("/api/v1/employees/" + field(body, "id"));
	}

	private RestTestClient.ResponseSpec put(URI location, String ifMatch, String name, String email, String hours) {
		return client.put().uri(location).header("If-Match", ifMatch).contentType(MediaType.APPLICATION_JSON)
				.body(json(name, email, hours)).exchange();
	}

	private RestTestClient.ResponseSpec delete(URI location, String ifMatch) {
		return client.delete().uri(location).header("If-Match", ifMatch).exchange();
	}

}
