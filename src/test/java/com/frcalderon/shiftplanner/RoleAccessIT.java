package com.frcalderon.shiftplanner;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class RoleAccessIT {

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private JdbcTemplate jdbc;

	private String storeId;
	private String employeeId;

	@BeforeEach
	void setUp() {
		jdbc.execute("truncate table stores, employees cascade");
		storeId = id(client.post().uri("/api/v1/stores").headers(tokens.asAdmin()).contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Centro\"}").exchange().expectStatus().isCreated());
		employeeId = id(client.post().uri("/api/v1/employees").headers(tokens.asAdmin())
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Ana\",\"email\":\"ana@example.com\",\"defaultContractedHours\":40}")
				.exchange().expectStatus().isCreated());
	}

	@Test
	void managerCannotWriteStoresAndNothingIsPersisted() {
		assertForbidden(client.post().uri("/api/v1/stores").headers(tokens.asManager())
				.contentType(MediaType.APPLICATION_JSON).body("{\"name\":\"Otra\"}").exchange());
		assertForbidden(client.put().uri("/api/v1/stores/" + storeId).headers(tokens.asManager())
				.header("If-Match", "0").contentType(MediaType.APPLICATION_JSON).body("{\"name\":\"Cambiada\"}")
				.exchange());
		assertForbidden(client.delete().uri("/api/v1/stores/" + storeId).headers(tokens.asManager())
				.header("If-Match", "0").exchange());

		assertThat(jdbc.queryForList("select name from stores", String.class)).containsExactly("Centro");
	}

	@Test
	void managerCannotWriteEmployeesAndNothingIsPersisted() {
		var json = "{\"name\":\"Bea\",\"email\":\"bea@example.com\",\"defaultContractedHours\":20}";
		assertForbidden(client.post().uri("/api/v1/employees").headers(tokens.asManager())
				.contentType(MediaType.APPLICATION_JSON).body(json).exchange());
		assertForbidden(client.put().uri("/api/v1/employees/" + employeeId).headers(tokens.asManager())
				.header("If-Match", "0").contentType(MediaType.APPLICATION_JSON).body(json).exchange());
		assertForbidden(client.delete().uri("/api/v1/employees/" + employeeId).headers(tokens.asManager())
				.header("If-Match", "0").exchange());

		assertThat(jdbc.queryForList("select name from employees", String.class)).containsExactly("Ana");
	}

	@Test
	void managerCannotCreateBalanceAdjustments() {
		assertForbidden(client.post().uri("/api/v1/employees/" + employeeId + "/balance/adjustments")
				.headers(tokens.asManager()).contentType(MediaType.APPLICATION_JSON)
				.body("{\"hours\":3.5,\"reason\":\"Extra\"}").exchange());

		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isZero();
	}

	@Test
	void managerCannotCloseAWeek() {
		assertForbidden(client.post().uri("/api/v1/stores/" + storeId + "/weeks/2020/10/close")
				.headers(tokens.asManager()).exchange());

		assertThat(jdbc.queryForObject("select count(*) from week_closures", Integer.class)).isZero();
	}

	@Test
	void managerCanReadStoresEmployeesAndBalanceHistory() {
		client.get().uri("/api/v1/stores").headers(tokens.asManager()).exchange().expectStatus().isOk();
		client.get().uri("/api/v1/employees").headers(tokens.asManager()).exchange().expectStatus().isOk();
		client.get().uri("/api/v1/employees/" + employeeId + "/balance/movements").headers(tokens.asManager())
				.exchange().expectStatus().isOk();
	}

	@Test
	void managerCanCreateAnAssignmentInTheirStore() {
		jdbc.update("insert into manager_stores (manager_id, store_id, created_by) values (?, ?::uuid, 'test')", "m-1",
				storeId);
		client.post().uri("/api/v1/stores/" + storeId + "/weeks/2026/43/assignments").headers(tokens.asManager("m-1"))
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employeeId + "\"}")
				.exchange().expectStatus().isCreated();

		assertThat(jdbc.queryForObject("select count(*) from weekly_assignments", Integer.class)).isEqualTo(1);
	}

	@Test
	void adminCanStillDoTheAdminOnlyOperations() {
		client.post().uri("/api/v1/stores").headers(tokens.asAdmin()).contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Otra\"}").exchange().expectStatus().isCreated();
		client.post().uri("/api/v1/employees/" + employeeId + "/balance/adjustments").headers(tokens.asAdmin())
				.contentType(MediaType.APPLICATION_JSON).body("{\"hours\":3.5,\"reason\":\"Extra\"}")
				.exchange().expectStatus().isCreated();
	}

	@Test
	void tokenWithoutKnownRolesIsForbiddenEverywhereUnderTheApi() {
		var none = TestTokens.bearer(tokens.withoutKnownRoles());
		assertForbidden(client.get().uri("/api/v1/stores").headers(none).exchange());
		assertForbidden(client.get().uri("/api/v1/stores/" + storeId).headers(none).exchange());
		assertForbidden(client.get().uri("/api/v1/employees").headers(none).exchange());
		assertForbidden(client.get().uri("/api/v1/stores/" + storeId + "/default-hours").headers(none).exchange());
		assertForbidden(client.get().uri("/api/v1/stores/" + storeId + "/weeks/2026/43").headers(none).exchange());
		assertForbidden(client.get().uri("/api/v1/stores/" + storeId + "/weeks/2026/43/assignments").headers(none)
				.exchange());
		assertForbidden(client.post().uri("/api/v1/stores").headers(none).contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Otra\"}").exchange());
		assertThat(jdbc.queryForList("select name from stores", String.class)).containsExactly("Centro");
	}

	@Test
	void forbiddenIsDistinctFromUnauthorized() {
		client.get().uri("/api/v1/stores").exchange().expectStatus().isUnauthorized();
	}

	private static String id(RestTestClient.ResponseSpec created) {
		var body = new String(created.expectBody().returnResult().getResponseBodyContent());
		var matcher = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(body);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

	private static void assertForbidden(RestTestClient.ResponseSpec response) {
		response.expectStatus().isForbidden()
				.expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
				.expectBody()
				.jsonPath("$.status").isEqualTo(403)
				.jsonPath("$.title").isEqualTo("Forbidden");
	}

}
