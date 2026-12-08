package com.frcalderon.shiftplanner.planning;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class ShiftApiIT {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	private String storeId;
	private String employeeId;
	private String assignmentId;

	@BeforeEach
	void cleanAndCreateAssignment() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		jdbc.execute("truncate table stores, employees cascade");
		storeId = id(client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Centro\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		openAllWeek(storeId);
		employeeId = createEmployee("Ana", "ana@example.com");
		assignmentId = createAssignment(employeeId, 43);
	}

	@Test
	void fullLifecycle() {
		var created = post(assignmentId, 1, "09:45", "14:00").expectStatus().isCreated()
				.expectHeader().doesNotExist("Location")
				.expectBody()
				.jsonPath("$.assignmentId").isEqualTo(assignmentId)
				.jsonPath("$.dayOfWeek").isEqualTo(1)
				.jsonPath("$.startTime").isEqualTo("09:45")
				.jsonPath("$.endTime").isEqualTo("14:00")
				.jsonPath("$.version").isEqualTo(0)
				.jsonPath("$.createdBy").isEqualTo(TestTokens.ADMIN_USERNAME)
				.returnResult().getResponseBodyContent();
		var id = id(created);
		assertThat(UUID.fromString(id).version()).isEqualTo(7);

		client.get().uri("/api/v1/shifts/" + id).exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.id").isEqualTo(id);

		put(id, "0", 2, "10:00", "15:30").expectStatus().isOk().expectBody()
				.jsonPath("$.dayOfWeek").isEqualTo(2)
				.jsonPath("$.startTime").isEqualTo("10:00")
				.jsonPath("$.endTime").isEqualTo("15:30")
				.jsonPath("$.assignmentId").isEqualTo(assignmentId)
				.jsonPath("$.version").isEqualTo(1);
		put(id, "0", 3, "10:00", "15:30").expectStatus().isEqualTo(412)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);

		delete(id, "0").expectStatus().isEqualTo(412);
		delete(id, "1").expectStatus().isNoContent();
		client.get().uri("/api/v1/shifts/" + id).exchange().expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		delete(id, "1").expectStatus().isNotFound();
		put(id, "1", 1, "09:00", "10:00").expectStatus().isNotFound();
	}

	@Test
	void putCannotMoveAShiftToAnotherAssignment() {
		var other = createAssignment(createEmployee("Bea", "bea@example.com"), 43);
		var id = id(post(assignmentId, 1, "09:00", "13:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());

		client.put().uri("/api/v1/shifts/" + id).header("If-Match", "0").contentType(MediaType.APPLICATION_JSON)
				.body("{\"assignmentId\":\"" + other + "\",\"dayOfWeek\":1,\"startTime\":\"09:00\","
						+ "\"endTime\":\"13:00\"}").exchange().expectStatus().isOk()
				.expectBody().jsonPath("$.assignmentId").isEqualTo(assignmentId);
	}

	@Test
	void splitShiftsOnTheSameDayAreAllowedAndListedByDayThenStart() {
		post(assignmentId, 2, "17:00", "21:00").expectStatus().isCreated();
		post(assignmentId, 2, "09:00", "13:00").expectStatus().isCreated();
		post(assignmentId, 1, "12:00", "20:00").expectStatus().isCreated();

		var body = client.get().uri("/api/v1/assignments/" + assignmentId + "/shifts").exchange()
				.expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
		var starts = Pattern.compile("\"(?:dayOfWeek)\":(\\d),\"startTime\":\"([0-9:]+)\"").matcher(body).results()
				.map(m -> m.group(1) + "@" + m.group(2)).toList();
		assertThat(starts).containsExactly("1@12:00", "2@09:00", "2@17:00");
	}

	@Test
	void listOnlyShowsTheShiftsOfThatAssignment() {
		var other = createAssignment(createEmployee("Bea", "bea@example.com"), 43);
		post(assignmentId, 1, "09:00", "13:00").expectStatus().isCreated();
		post(other, 1, "09:00", "13:00").expectStatus().isCreated();

		client.get().uri("/api/v1/assignments/" + assignmentId + "/shifts").exchange().expectBody()
				.jsonPath("$.items.length()").isEqualTo(1)
				.jsonPath("$.items[0].assignmentId").isEqualTo(assignmentId);
		client.get().uri("/api/v1/assignments/" + createAssignment(createEmployee("Cai", "cai@example.com"), 43)
				+ "/shifts").exchange().expectBody().jsonPath("$.items.length()").isEqualTo(0);
	}

	@Test
	void closedDayAndOutsideHoursAreRejectedAndEdgesAreAllowed() {
		setDefaultHours(storeId, "09:00", "21:00", 7);

		post(assignmentId, 7, "10:00", "12:00").expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON).expectBody()
				.jsonPath("$.code").isEqualTo("STORE_CLOSED")
				.jsonPath("$.dayOfWeek").isEqualTo(7);
		post(assignmentId, 1, "08:45", "12:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OUTSIDE_STORE_HOURS")
				.jsonPath("$.dayOfWeek").isEqualTo(1)
				.jsonPath("$.opensAt").isEqualTo("09:00")
				.jsonPath("$.closesAt").isEqualTo("21:00");
		post(assignmentId, 1, "18:00", "21:15").expectStatus().isEqualTo(409);
		post(assignmentId, 1, "09:00", "21:00").expectStatus().isCreated();
		assertThat(jdbc.queryForObject("select count(*) from shifts", Integer.class)).isEqualTo(1);
	}

	@Test
	void weekOverrideWinsOverTheDefaultHoursAndStoreHoursAreCheckedBeforeOverlap() {
		setDefaultHours(storeId, "09:00", "21:00", 7);
		var override = "{\"days\":[" + IntStream.rangeClosed(1, 7).mapToObj(d -> d == 1
				? "{\"dayOfWeek\":1,\"closed\":false,\"opensAt\":\"12:00\",\"closesAt\":\"16:00\"}"
				: "{\"dayOfWeek\":%d,\"closed\":true}".formatted(d)).collect(Collectors.joining(",")) + "]}";
		client.put().uri("/api/v1/stores/" + storeId + "/schedules/2026/43").contentType(MediaType.APPLICATION_JSON)
				.body(override).exchange().expectStatus().isOk();

		post(assignmentId, 1, "09:00", "13:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OUTSIDE_STORE_HOURS")
				.jsonPath("$.opensAt").isEqualTo("12:00");
		post(assignmentId, 2, "12:00", "14:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("STORE_CLOSED");
		var id = id(post(assignmentId, 1, "12:00", "16:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		post(assignmentId, 1, "11:00", "13:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OUTSIDE_STORE_HOURS");
		put(id, "0", 1, "12:00", "17:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OUTSIDE_STORE_HOURS");
		put(id, "0", 3, "12:00", "14:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("STORE_CLOSED");
		put(id, "0", 1, "13:00", "15:00").expectStatus().isOk();
	}

	@Test
	void storeWithoutConfiguredHoursIsClosed() {
		var bare = id(client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Sin horario\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		var assignment = id(client.post().uri("/api/v1/stores/" + bare + "/weeks/2026/43/assignments")
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employeeId + "\"}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());

		post(assignment, 1, "09:00", "13:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("STORE_CLOSED");
	}

	@Test
	void overlappingShiftsAreRejectedWithTheConflictingId() {
		var first = id(post(assignmentId, 1, "10:00", "14:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());

		post(assignmentId, 1, "13:00", "17:00").expectStatus().isEqualTo(409)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OVERLAP")
				.jsonPath("$.conflictingShiftId").isEqualTo(first)
				.jsonPath("$.conflictingStoreId").isEqualTo(storeId)
				.jsonPath("$.conflictingStoreName").isEqualTo("Centro")
				.jsonPath("$.conflictingDayOfWeek").isEqualTo(1)
				.jsonPath("$.conflictingStartTime").isEqualTo("10:00")
				.jsonPath("$.conflictingEndTime").isEqualTo("14:00")
				.jsonPath("$.conflictingStoreHidden").isEqualTo(false);
		post(assignmentId, 1, "11:00", "12:00").expectStatus().isEqualTo(409);
		post(assignmentId, 1, "08:00", "20:00").expectStatus().isEqualTo(409);
		post(assignmentId, 1, "14:00", "18:00").expectStatus().isCreated();
		post(assignmentId, 1, "06:00", "10:00").expectStatus().isCreated();
		post(assignmentId, 2, "10:00", "14:00").expectStatus().isCreated();
		assertThat(jdbc.queryForObject("select count(*) from shifts", Integer.class)).isEqualTo(4);
	}

	@Test
	void overlapIsDetectedAcrossStoresOfTheSameEmployeeAndWeekOnly() {
		var otherStore = id(client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Norte\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		openAllWeek(otherStore);
		var elsewhere = id(client.post().uri("/api/v1/stores/" + otherStore + "/weeks/2026/43/assignments")
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employeeId + "\"}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
		var nextWeek = createAssignment(employeeId, 44);
		var otherEmployee = createAssignment(createEmployee("Bea", "bea@example.com"), 43);
		var inCentro = id(post(assignmentId, 3, "09:00", "13:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());

		post(elsewhere, 3, "12:00", "16:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OVERLAP")
				.jsonPath("$.conflictingShiftId").isEqualTo(inCentro)
				.jsonPath("$.conflictingStoreId").isEqualTo(storeId)
				.jsonPath("$.conflictingStoreName").isEqualTo("Centro")
				.jsonPath("$.conflictingDayOfWeek").isEqualTo(3)
				.jsonPath("$.conflictingStartTime").isEqualTo("09:00")
				.jsonPath("$.conflictingEndTime").isEqualTo("13:00");
		var norteShift = id(post(elsewhere, 3, "13:00", "16:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		put(norteShift, "0", 3, "12:00", "16:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OVERLAP")
				.jsonPath("$.conflictingShiftId").isEqualTo(inCentro)
				.jsonPath("$.conflictingStoreId").isEqualTo(storeId)
				.jsonPath("$.conflictingStoreName").isEqualTo("Centro")
				.jsonPath("$.conflictingEndTime").isEqualTo("13:00");
		post(nextWeek, 3, "09:00", "13:00").expectStatus().isCreated();
		post(otherEmployee, 3, "09:00", "13:00").expectStatus().isCreated();
	}

	@Test
	void updateDoesNotConflictWithItselfButDoesWithOthers() {
		var id = id(post(assignmentId, 1, "10:00", "14:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		var other = id(post(assignmentId, 1, "16:00", "18:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());

		put(id, "0", 1, "11:00", "15:00").expectStatus().isOk().expectBody().jsonPath("$.version").isEqualTo(1);
		put(id, "1", 1, "15:00", "17:00").expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("SHIFT_OVERLAP")
				.jsonPath("$.conflictingShiftId").isEqualTo(other)
				.jsonPath("$.conflictingStoreId").isEqualTo(storeId)
				.jsonPath("$.conflictingStartTime").isEqualTo("16:00");
		put(id, "1", 1, "14:00", "16:00").expectStatus().isOk();
		client.get().uri("/api/v1/shifts/" + id).exchange().expectBody().jsonPath("$.startTime").isEqualTo("14:00");
	}

	@Test
	void validationErrorsReturn400WithFieldAndCode() {
		post(assignmentId, 1, "18:00", "09:00").expectStatus().isBadRequest()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON).expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("endTime")
				.jsonPath("$.errors[0].code").isEqualTo("InvalidTimeRange");
		post(assignmentId, 1, "09:00", "09:00").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidTimeRange");
		post(assignmentId, 1, "09:07", "18:00").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("startTime")
				.jsonPath("$.errors[0].code").isEqualTo("InvalidTimeGranularity");
		post(assignmentId, 1, "9:00", "18:00").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidTimeFormat");
		post(assignmentId, 1, "09:00:00", "18:00").expectStatus().isBadRequest();
		post(assignmentId, 0, "09:00", "18:00").expectStatus().isBadRequest();
		post(assignmentId, 8, "09:00", "18:00").expectStatus().isBadRequest();
		client.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON).body("{}").exchange()
				.expectStatus().isBadRequest().expectBody().jsonPath("$.errors.length()").isEqualTo(4);
		assertThat(jdbc.queryForObject("select count(*) from shifts", Integer.class)).isZero();
		post(assignmentId, 7, "00:00", "23:45").expectStatus().isCreated();
	}

	@Test
	void updateValidatesToo() {
		var id = id(post(assignmentId, 1, "09:00", "13:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());

		put(id, "0", 1, "13:00", "09:00").expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("endTime");
		put(id, "0", 1, "09:00", "3pm").expectStatus().isBadRequest();
		client.get().uri("/api/v1/shifts/" + id).exchange().expectBody().jsonPath("$.version").isEqualTo(0)
				.jsonPath("$.endTime").isEqualTo("13:00");
	}

	@Test
	void requestsWithoutTokenReturn401() {
		var anonymous = client.mutate().defaultHeaders(headers -> headers.remove("Authorization")).build();

		anonymous.get().uri("/api/v1/shifts/" + UUID.randomUUID()).exchange().expectStatus().isUnauthorized()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		anonymous.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON).body("{}").exchange()
				.expectStatus().isUnauthorized();
		anonymous.get().uri("/api/v1/assignments/" + assignmentId + "/shifts").exchange().expectStatus()
				.isUnauthorized();
	}

	@Test
	void putWithoutRequiredFieldsReportsTheRequestFields() {
		var id = id(post(assignmentId, 1, "09:00", "13:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());

		client.put().uri("/api/v1/shifts/" + id).header("If-Match", "0").contentType(MediaType.APPLICATION_JSON)
				.body("{}").exchange().expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors.length()").isEqualTo(3)
				.jsonPath("$.errors[?(@.field=='dayOfWeek')].code").isEqualTo("NotNull")
				.jsonPath("$.errors[?(@.field=='startTime')].code").isEqualTo("NotNull")
				.jsonPath("$.errors[?(@.field=='endTime')].code").isEqualTo("NotNull");
	}

	@Test
	void unknownAssignmentOrShiftReturns404() {
		post(UUID.randomUUID().toString(), 1, "09:00", "13:00").expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		client.get().uri("/api/v1/assignments/" + UUID.randomUUID() + "/shifts").exchange()
				.expectStatus().isNotFound();
		client.get().uri("/api/v1/shifts/" + UUID.randomUUID()).exchange().expectStatus().isNotFound();
	}

	@Test
	void putAndDeleteRequireAValidIfMatch() {
		var id = id(post(assignmentId, 1, "09:00", "13:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		var body = "{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"15:00\"}";

		client.put().uri("/api/v1/shifts/" + id).contentType(MediaType.APPLICATION_JSON).body(body).exchange()
				.expectStatus().isEqualTo(428).expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
		client.delete().uri("/api/v1/shifts/" + id).exchange().expectStatus().isEqualTo(428);
		put(id, "abc", 2, "10:00", "15:00").expectStatus().isBadRequest();
		delete(id, "-1").expectStatus().isBadRequest();
		client.get().uri("/api/v1/shifts/" + id).exchange().expectBody().jsonPath("$.dayOfWeek").isEqualTo(1);
	}

	@Test
	void deletingTheAssignmentDeletesItsShifts() {
		var otherAssignment = createAssignment(createEmployee("Bea", "bea@example.com"), 43);
		var mine = id(post(assignmentId, 1, "09:00", "13:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		post(assignmentId, 2, "09:00", "13:00").expectStatus().isCreated();
		var others = id(post(otherAssignment, 1, "09:00", "13:00").expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());

		client.delete().uri("/api/v1/assignments/" + assignmentId).header("If-Match", "0").exchange()
				.expectStatus().isNoContent();

		client.get().uri("/api/v1/shifts/" + mine).exchange().expectStatus().isNotFound();
		client.get().uri("/api/v1/shifts/" + others).exchange().expectStatus().isOk();
		assertThat(jdbc.queryForObject("select count(*) from shifts", Integer.class)).isEqualTo(1);
	}

	private String createEmployee(String name, String email) {
		return id(client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"defaultContractedHours\":20}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
	}

	private String createAssignment(String employee, int week) {
		return id(client.post().uri("/api/v1/stores/" + storeId + "/weeks/2026/" + week + "/assignments")
				.contentType(MediaType.APPLICATION_JSON).body("{\"employeeId\":\"" + employee + "\"}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
	}

	private RestTestClient.ResponseSpec post(String assignment, int day, String start, String end) {
		return client.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body("{\"assignmentId\":\"" + assignment + "\",\"dayOfWeek\":" + day + ",\"startTime\":\"" + start
						+ "\",\"endTime\":\"" + end + "\"}").exchange();
	}

	private RestTestClient.ResponseSpec put(String id, String ifMatch, int day, String start, String end) {
		return client.put().uri("/api/v1/shifts/" + id).header("If-Match", ifMatch)
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"dayOfWeek\":" + day + ",\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\"}")
				.exchange();
	}

	private RestTestClient.ResponseSpec delete(String id, String ifMatch) {
		return client.delete().uri("/api/v1/shifts/" + id).header("If-Match", ifMatch).exchange();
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
		return matcher.group(1);
	}

}
