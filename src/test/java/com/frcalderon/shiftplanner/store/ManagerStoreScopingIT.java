package com.frcalderon.shiftplanner.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.InMemoryManagerDirectory;
import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(InMemoryManagerDirectory.Config.class)
class ManagerStoreScopingIT {

	private static final String JSON_PROBLEM = "application/problem+json";

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private InMemoryManagerDirectory directory;

	private final String managerSub = UUID.randomUUID().toString();
	private final String idleManagerSub = UUID.randomUUID().toString();

	private String storeA;
	private String storeB;
	private String employeeId;
	private String employee2Id;
	private String assignmentA;
	private String assignmentB;
	private String shiftA;
	private String shiftB;

	@BeforeEach
	void setUp() {
		jdbc.execute("truncate table stores, employees, manager_stores cascade");
		directory.clear();
		directory.add(managerSub, "marta");
		directory.add(idleManagerSub, "ivan");
		storeA = createStore("Store A");
		storeB = createStore("Store B");
		openAllWeek(storeA);
		openAllWeek(storeB);
		employeeId = createEmployee("Ana", "ana@example.com");
		employee2Id = createEmployee("Beto", "beto@example.com");
		assignmentA = createAssignment(storeA, employeeId);
		assignmentB = createAssignment(storeB, employee2Id);
		shiftA = createShift(assignmentA);
		shiftB = createShift(assignmentB);
		admin().put().uri("/api/v1/managers/" + managerSub + "/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"storeIds\":[\"" + storeA + "\"]}").exchange().expectStatus().isOk();
	}

	@Test
	void managerListsOnlyTheirStores() {
		manager().get().uri("/api/v1/stores").exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.content.length()").isEqualTo(1)
				.jsonPath("$.content[0].id").isEqualTo(storeA)
				.jsonPath("$.page.totalElements").isEqualTo(1);
	}

	@Test
	void adminListsEverything() {
		admin().get().uri("/api/v1/stores").exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.content.length()").isEqualTo(2);
		admin().get().uri("/api/v1/stores/" + storeB).exchange().expectStatus().isOk();
	}

	@Test
	void managerGetsTheirStoreButNotAnother() {
		manager().get().uri("/api/v1/stores/" + storeA).exchange().expectStatus().isOk();
		assertForbidden(manager().get().uri("/api/v1/stores/" + storeB).exchange());
	}

	@Test
	void managerCannotProbeUnknownStores() {
		assertForbidden(manager().get().uri("/api/v1/stores/" + UUID.randomUUID()).exchange());
		admin().get().uri("/api/v1/stores/" + UUID.randomUUID()).exchange().expectStatus().isNotFound();
	}

	@Test
	void managerWithoutStoresSeesAnEmptyListAndNoStore() {
		var idle = client.mutate().defaultHeaders(TestTokens.bearer(tokens.manager(idleManagerSub))).build();

		idle.get().uri("/api/v1/stores").exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.content.length()").isEqualTo(0)
				.jsonPath("$.page.totalElements").isEqualTo(0);
		assertForbidden(idle.get().uri("/api/v1/stores/" + storeA).exchange());
	}

	@Test
	void scheduleOperationsAreScoped() {
		manager().get().uri("/api/v1/stores/" + storeA + "/default-hours").exchange().expectStatus().isOk();
		assertForbidden(manager().get().uri("/api/v1/stores/" + storeB + "/default-hours").exchange());
		manager().put().uri("/api/v1/stores/" + storeA + "/default-hours").contentType(MediaType.APPLICATION_JSON)
				.body(allWeek("08:00", "22:00")).exchange().expectStatus().isOk();
		assertForbidden(manager().put().uri("/api/v1/stores/" + storeB + "/default-hours")
				.contentType(MediaType.APPLICATION_JSON).body(allWeek("08:00", "22:00")).exchange());
		manager().get().uri("/api/v1/stores/" + storeA + "/weeks/2026/43/effective-schedule").exchange()
				.expectStatus().isOk();
		assertForbidden(manager().get().uri("/api/v1/stores/" + storeB + "/weeks/2026/43/effective-schedule")
				.exchange());
		assertForbidden(manager().get().uri("/api/v1/stores/" + storeB + "/schedules/2026/43").exchange());
		assertForbidden(manager().put().uri("/api/v1/stores/" + storeB + "/schedules/2026/44")
				.contentType(MediaType.APPLICATION_JSON).body(allWeek("08:00", "22:00")).exchange());
		assertForbidden(manager().delete().uri("/api/v1/stores/" + storeB + "/schedules/2026/43").exchange());
		assertThat(jdbc.queryForObject("select count(*) from store_schedules", Integer.class)).isZero();
	}

	@Test
	void assignmentOperationsAreScoped() {
		manager().get().uri("/api/v1/stores/" + storeA + "/weeks/2026/43/assignments").exchange().expectStatus()
				.isOk();
		assertForbidden(manager().get().uri("/api/v1/stores/" + storeB + "/weeks/2026/43/assignments").exchange());

		manager().post().uri("/api/v1/stores/" + storeA + "/weeks/2026/43/assignments")
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employee2Id + "\"}").exchange()
				.expectStatus().isCreated();
		assertForbidden(manager().post().uri("/api/v1/stores/" + storeB + "/weeks/2026/43/assignments")
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employee2Id + "\"}").exchange());

		manager().put().uri("/api/v1/assignments/" + assignmentA).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).body("{\"contractedHours\":20}").exchange().expectStatus()
				.isOk();
		assertForbidden(manager().put().uri("/api/v1/assignments/" + assignmentB).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).body("{\"contractedHours\":20}").exchange());
		assertForbidden(manager().delete().uri("/api/v1/assignments/" + assignmentB).header("If-Match", "0")
				.exchange());
		manager().get().uri("/api/v1/assignments/" + assignmentA + "/hours").exchange().expectStatus().isOk();
		assertForbidden(manager().get().uri("/api/v1/assignments/" + assignmentB + "/hours").exchange());
		assertForbidden(manager().get().uri("/api/v1/assignments/" + assignmentB + "/shifts").exchange());
		assertThat(jdbc.queryForObject("select count(*) from weekly_assignments where store_id = ?::uuid",
				Integer.class, storeB)).isEqualTo(1);
	}

	@Test
	void shiftOperationsAreScoped() {
		manager().get().uri("/api/v1/shifts/" + shiftA).exchange().expectStatus().isOk();
		assertForbidden(manager().get().uri("/api/v1/shifts/" + shiftB).exchange());
		manager().post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body(shiftBody(assignmentA, 2)).exchange().expectStatus().isCreated();
		assertForbidden(manager().post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body(shiftBody(assignmentB, 2)).exchange());
		manager().put().uri("/api/v1/shifts/" + shiftA).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).body(shiftBody(assignmentA, 3)).exchange()
				.expectStatus().isOk();
		assertForbidden(manager().put().uri("/api/v1/shifts/" + shiftB).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).body(shiftBody(assignmentB, 3)).exchange());
		assertForbidden(manager().delete().uri("/api/v1/shifts/" + shiftB).header("If-Match", "0").exchange());
		manager().delete().uri("/api/v1/shifts/" + shiftA).header("If-Match", "1").exchange().expectStatus()
				.isNoContent();
		assertThat(jdbc.queryForObject("select count(*) from shifts", Integer.class)).isEqualTo(2);
	}

	@Test
	void weekOverviewIsScoped() {
		manager().get().uri("/api/v1/stores/" + storeA + "/weeks/2026/43").exchange().expectStatus().isOk();
		assertForbidden(manager().get().uri("/api/v1/stores/" + storeB + "/weeks/2026/43").exchange());
	}

	@Test
	void adminIsNotScopedOnAnyContext() {
		admin().get().uri("/api/v1/stores/" + storeB + "/default-hours").exchange().expectStatus().isOk();
		admin().get().uri("/api/v1/assignments/" + assignmentB + "/hours").exchange().expectStatus().isOk();
		admin().get().uri("/api/v1/shifts/" + shiftB).exchange().expectStatus().isOk();
		admin().get().uri("/api/v1/stores/" + storeB + "/weeks/2026/43").exchange().expectStatus().isOk();
	}

	@Test
	void employeesAndBalanceHistoryAreNotScoped() {
		manager().get().uri("/api/v1/employees").exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.content.length()").isEqualTo(2);
		manager().get().uri("/api/v1/employees/" + employeeId + "/balance/movements").exchange().expectStatus()
				.isOk();
	}

	@Test
	void managerCannotUseTheManagerEndpoints() {
		assertForbidden(manager().get().uri("/api/v1/managers").exchange());
		assertForbidden(manager().get().uri("/api/v1/managers/" + managerSub + "/stores").exchange());
		assertForbidden(manager().put().uri("/api/v1/managers/" + managerSub + "/stores")
				.contentType(MediaType.APPLICATION_JSON).body("{\"storeIds\":[\"" + storeB + "\"]}").exchange());
		assertThat(jdbc.queryForList("select store_id::text from manager_stores", String.class))
				.containsExactly(storeA);
	}

	@Test
	void adminListsAndAssignsManagers() {
		admin().get().uri("/api/v1/managers").exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.length()").isEqualTo(2)
				.jsonPath("$[0].username").isEqualTo("ivan")
				.jsonPath("$[0].id").isEqualTo(idleManagerSub)
				.jsonPath("$[1].username").isEqualTo("marta")
				.jsonPath("$[1].email").isEqualTo("marta@example.com");

		admin().get().uri("/api/v1/managers/" + managerSub + "/stores").exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.managerId").isEqualTo(managerSub)
				.jsonPath("$.storeIds.length()").isEqualTo(1);

		var replace = "{\"storeIds\":[\"" + storeB + "\",\"" + storeB + "\"]}";
		for (int i = 0; i < 2; i++) {
			admin().put().uri("/api/v1/managers/" + managerSub + "/stores").contentType(MediaType.APPLICATION_JSON)
					.body(replace).exchange().expectStatus().isOk().expectBody()
					.jsonPath("$.storeIds.length()").isEqualTo(1)
					.jsonPath("$.storeIds[0]").isEqualTo(storeB);
		}
		manager().get().uri("/api/v1/stores/" + storeB).exchange().expectStatus().isOk();
		assertForbidden(manager().get().uri("/api/v1/stores/" + storeA).exchange());

		admin().put().uri("/api/v1/managers/" + managerSub + "/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"storeIds\":[]}").exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.storeIds.length()").isEqualTo(0);
		manager().get().uri("/api/v1/stores").exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.content.length()").isEqualTo(0);
	}

	@Test
	void assigningToUnknownManagerOrStoresIsNotFoundAndChangesNothing() {
		admin().put().uri("/api/v1/managers/" + UUID.randomUUID() + "/stores")
				.contentType(MediaType.APPLICATION_JSON).body("{\"storeIds\":[\"" + storeA + "\"]}").exchange()
				.expectStatus().isNotFound().expectHeader().contentTypeCompatibleWith(JSON_PROBLEM);
		var missing = UUID.randomUUID();
		admin().put().uri("/api/v1/managers/" + managerSub + "/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"storeIds\":[\"" + storeB + "\",\"" + missing + "\"]}").exchange().expectStatus()
				.isNotFound().expectBody().jsonPath("$.detail").value(detail -> assertThat((String) detail)
						.contains(missing.toString()).doesNotContain(storeB));
		admin().put().uri("/api/v1/managers/" + managerSub + "/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{}").exchange().expectStatus().isBadRequest();
		admin().put().uri("/api/v1/managers/" + managerSub + "/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"storeIds\":[null]}").exchange().expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("storeIds").jsonPath("$.errors[0].code").isEqualTo("NotNull");
		admin().put().uri("/api/v1/managers/" + "a".repeat(300) + "/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"storeIds\":[]}").exchange().expectStatus().isBadRequest();
		assertThat(jdbc.queryForList("select store_id::text from manager_stores", String.class))
				.containsExactly(storeA);
	}

	@Test
	void deletingAStoreRemovesItsManagerAssignments() {
		var extra = createStore("Store C");
		admin().put().uri("/api/v1/managers/" + managerSub + "/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"storeIds\":[\"" + storeA + "\",\"" + extra + "\"]}").exchange().expectStatus().isOk();

		admin().delete().uri("/api/v1/stores/" + extra).header("If-Match", "0").exchange().expectStatus()
				.isNoContent();

		assertThat(jdbc.queryForList("select store_id::text from manager_stores", String.class))
				.containsExactly(storeA);
	}

	@Test
	void publishingAWeekIsAllowedInTheManagersStoreAndForbiddenInAnother() {
		var publishUri = "/api/v1/stores/%s/weeks/2099/10/publish";
		admin().post().uri("/api/v1/stores/" + storeA + "/weeks/2099/10/assignments")
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employeeId + "\"}").exchange()
				.expectStatus().isCreated();
		admin().post().uri("/api/v1/stores/" + storeB + "/weeks/2099/10/assignments")
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employee2Id + "\"}").exchange()
				.expectStatus().isCreated();

		manager().post().uri(publishUri.formatted(storeA)).exchange().expectStatus().isCreated().expectBody()
				.jsonPath("$.publishedBy").isEqualTo(TestTokens.MANAGER_USERNAME);
		assertForbidden(manager().post().uri(publishUri.formatted(storeB)).exchange());
		assertForbidden(manager().post().uri(publishUri.formatted(UUID.randomUUID())).exchange());

		assertThat(jdbc.queryForObject("select count(*) from week_publications where store_id = ?::uuid",
				Integer.class, storeB)).isZero();
	}

	@Test
	void overlapWithAShiftOfAnUnmanagedStoreHidesTheStoreButKeepsDayAndTimes() {
		var ownStoreAssignment = createAssignment(storeA, employee2Id);
		var hidden = id(admin().post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body(shiftBody(assignmentB, 5)).exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		var overlapping = shiftBody(ownStoreAssignment, 5);

		manager().post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON).body(overlapping).exchange()
				.expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OVERLAP")
				.jsonPath("$.conflictingShiftId").isEqualTo(hidden)
				.jsonPath("$.conflictingDayOfWeek").isEqualTo(5)
				.jsonPath("$.conflictingStartTime").isEqualTo("09:00")
				.jsonPath("$.conflictingEndTime").isEqualTo("13:00")
				.jsonPath("$.conflictingStoreHidden").isEqualTo(true)
				.jsonPath("$.conflictingStoreId").doesNotExist()
				.jsonPath("$.conflictingStoreName").doesNotExist();

		admin().post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON).body(overlapping).exchange()
				.expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.conflictingStoreId").isEqualTo(storeB)
				.jsonPath("$.conflictingStoreName").isEqualTo("Store B")
				.jsonPath("$.conflictingStoreHidden").isEqualTo(false);
	}

	@Test
	void anotherManagersAssignmentsDoNotLeak() {
		var idle = client.mutate().defaultHeaders(TestTokens.bearer(tokens.manager(idleManagerSub))).build();
		assertForbidden(idle.get().uri("/api/v1/stores/" + storeA + "/default-hours").exchange());
		assertForbidden(idle.get().uri("/api/v1/assignments/" + assignmentA + "/hours").exchange());
		assertForbidden(idle.get().uri("/api/v1/shifts/" + shiftA).exchange());
	}

	private RestTestClient admin() {
		return client.mutate().defaultHeaders(tokens.asAdmin()).build();
	}

	private RestTestClient manager() {
		return client.mutate().defaultHeaders(tokens.asManager(managerSub)).build();
	}

	private static void assertForbidden(RestTestClient.ResponseSpec response) {
		response.expectStatus().isForbidden()
				.expectHeader().contentTypeCompatibleWith(JSON_PROBLEM)
				.expectBody().jsonPath("$.status").isEqualTo(403);
	}

	private String createStore(String name) {
		return id(admin().post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
	}

	private String createEmployee(String name, String email) {
		return id(admin().post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"defaultContractedHours\":40}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
	}

	private String createAssignment(String store, String employee) {
		return id(admin().post().uri("/api/v1/stores/" + store + "/weeks/2026/43/assignments")
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employee + "\"}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
	}

	private String createShift(String assignment) {
		return id(admin().post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body(shiftBody(assignment, 1)).exchange().expectStatus().isCreated().expectBody().returnResult()
				.getResponseBodyContent());
	}

	private static String shiftBody(String assignment, int day) {
		return "{\"assignmentId\":\"" + assignment + "\",\"dayOfWeek\":" + day
				+ ",\"startTime\":\"09:00\",\"endTime\":\"13:00\"}";
	}

	private void openAllWeek(String store) {
		admin().put().uri("/api/v1/stores/" + store + "/default-hours").contentType(MediaType.APPLICATION_JSON)
				.body(allWeek("00:00", "23:45")).exchange().expectStatus().isOk();
	}

	private static String allWeek(String opensAt, String closesAt) {
		return "{\"days\":[" + IntStream.rangeClosed(1, 7)
				.mapToObj(d -> "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"%s\",\"closesAt\":\"%s\"}"
						.formatted(d, opensAt, closesAt))
				.collect(Collectors.joining(",")) + "]}";
	}

	private static String id(byte[] body) {
		var matcher = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

}
