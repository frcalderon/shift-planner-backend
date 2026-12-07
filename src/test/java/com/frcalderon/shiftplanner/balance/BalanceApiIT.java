package com.frcalderon.shiftplanner.balance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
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
class BalanceApiIT {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void authenticateAsAdmin() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
	}

	@BeforeEach
	void clean() {
		jdbc.execute("truncate table employees cascade");
	}

	private String createEmployee() {
		var body = new String(client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Ana\",\"email\":\"ana@example.com\",\"defaultContractedHours\":40}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
		var matcher = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(body);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

	private RestTestClient.ResponseSpec adjust(String employeeId, String json) {
		return client.post().uri("/api/v1/employees/" + employeeId + "/balance/adjustments")
				.contentType(MediaType.APPLICATION_JSON).body(json).exchange();
	}

	@Test
	void positiveAndNegativeAdjustmentsAreReflectedInTheEmployee() {
		var id = createEmployee();

		var first = adjust(id, "{\"hours\":3.5,\"reason\":\"Extra hours\"}").expectStatus().isCreated()
				.expectHeader().doesNotExist("Location")
				.expectBody()
				.jsonPath("$.movement.employeeId").isEqualTo(id)
				.jsonPath("$.movement.type").isEqualTo("MANUAL_ADJUSTMENT")
				.jsonPath("$.movement.reason").isEqualTo("Extra hours")
				.jsonPath("$.movement.createdBy").isEqualTo(TestTokens.ADMIN_USERNAME)
				.jsonPath("$.currentBalance").isEqualTo(3.5)
				.returnResult();
		assertThat(new String(first.getResponseBodyContent()))
				.contains("\"hours\":3.50").contains("\"currentBalance\":3.50");

		adjust(id, "{\"hours\":-5,\"reason\":\"Compensation\"}").expectStatus().isCreated()
				.expectBody().jsonPath("$.currentBalance").isEqualTo(-1.5);

		var employee = client.get().uri("/api/v1/employees/" + id).exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.version").isEqualTo(0).returnResult();
		assertThat(new String(employee.getResponseBodyContent())).contains("\"currentBalance\":-1.50");
		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isEqualTo(2);
	}

	@Test
	void invalidAdjustmentsReturn400AndStoreNothing() {
		var id = createEmployee();

		adjust(id, "{\"hours\":0,\"reason\":\"r\"}").expectStatus().isBadRequest()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody().jsonPath("$.errors[0].field").isEqualTo("hours")
				.jsonPath("$.errors[0].code").isEqualTo("NotZero");
		adjust(id, "{\"hours\":1.005,\"reason\":\"r\"}").expectStatus().isBadRequest()
				.expectBody().jsonPath("$.errors[0].code").isEqualTo("Scale");
		adjust(id, "{\"hours\":10000,\"reason\":\"r\"}").expectStatus().isBadRequest()
				.expectBody().jsonPath("$.errors[0].code").isEqualTo("Max");
		adjust(id, "{\"hours\":1,\"reason\":\"   \"}").expectStatus().isBadRequest()
				.expectBody().jsonPath("$.errors[0].field").isEqualTo("reason");
		adjust(id, "{\"hours\":1,\"reason\":\"" + "a".repeat(501) + "\"}").expectStatus().isBadRequest();
		adjust(id, "{}").expectStatus().isBadRequest();

		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isZero();
		client.get().uri("/api/v1/employees/" + id).exchange()
				.expectBody().jsonPath("$.currentBalance").isEqualTo(0);
	}

	@Test
	void unknownEmployeeReturns404() {
		adjust(UUID.randomUUID().toString(), "{\"hours\":1,\"reason\":\"r\"}").expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isZero();
	}

	@Test
	void movementsAreListedNewestFirstWithPagingAndFilters() {
		var id = createEmployee();
		adjust(id, "{\"hours\":1,\"reason\":\"first\"}").expectStatus().isCreated();
		adjust(id, "{\"hours\":2,\"reason\":\"second\"}").expectStatus().isCreated();
		adjust(id, "{\"hours\":3,\"reason\":\"third\"}").expectStatus().isCreated();
		jdbc.update("update balance_movements set created_at = '2026-03-28T23:00:00Z' where reason = 'first'");
		jdbc.update("update balance_movements set created_at = '2026-03-29T21:59:59Z' where reason = 'second'");
		jdbc.update("update balance_movements set created_at = '2026-03-29T22:00:00Z' where reason = 'third'");
		var base = "/api/v1/employees/" + id + "/balance/movements";

		client.get().uri(base).exchange().expectStatus().isOk()
				.expectBody()
				.jsonPath("$.content[0].reason").isEqualTo("third")
				.jsonPath("$.content[1].reason").isEqualTo("second")
				.jsonPath("$.content[2].reason").isEqualTo("first")
				.jsonPath("$.page.totalElements").isEqualTo(3)
				.jsonPath("$.page.size").isEqualTo(20);
		client.get().uri(base + "?size=2&page=1").exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.content.length()").isEqualTo(1)
				.jsonPath("$.content[0].reason").isEqualTo("first")
				.jsonPath("$.page.totalPages").isEqualTo(2);
		client.get().uri(base + "?from=2026-03-29&to=2026-03-29").exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.content.length()").isEqualTo(2)
				.jsonPath("$.content[0].reason").isEqualTo("second")
				.jsonPath("$.content[1].reason").isEqualTo("first");
		client.get().uri(base + "?type=WEEK_CLOSURE").exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.content.length()").isEqualTo(0).jsonPath("$.page.totalElements").isEqualTo(0);
		client.get().uri(base + "?type=MANUAL_ADJUSTMENT&from=2026-03-30").exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.content[0].reason").isEqualTo("third").jsonPath("$.content.length()").isEqualTo(1);
	}

	@Test
	void invalidListQueriesReturn400() {
		var id = createEmployee();
		var base = "/api/v1/employees/" + id + "/balance/movements";

		client.get().uri(base + "?type=NOPE").exchange().expectStatus().isBadRequest()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody().jsonPath("$.errors[0].field").isEqualTo("type");
		client.get().uri(base + "?from=2026-10-02&to=2026-10-01").exchange().expectStatus().isBadRequest()
				.expectBody().jsonPath("$.errors[0].field").isEqualTo("from");
		client.get().uri(base + "?from=nope").exchange().expectStatus().isBadRequest();
		client.get().uri(base + "?size=0").exchange().expectStatus().isBadRequest();
	}

	@Test
	void listOfUnknownEmployeeReturns404() {
		client.get().uri("/api/v1/employees/" + UUID.randomUUID() + "/balance/movements").exchange()
				.expectStatus().isNotFound().expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
	}

}
