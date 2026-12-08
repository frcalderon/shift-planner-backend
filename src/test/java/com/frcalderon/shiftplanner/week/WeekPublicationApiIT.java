package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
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
class WeekPublicationApiIT {

	private static final String PUBLISH_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/publish";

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

	private void publishExpecting(List<String> notified) {
		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isCreated().expectBody()
				.jsonPath("$.notifiedEmployeeIds").value(ids -> assertThat(strings(ids))
						.containsExactlyInAnyOrderElementsOf(notified));
	}

	@Test
	void firstPublicationNotifiesEveryAssignedEmployeeAndPersistsTheSnapshot() {
		var plan = fixtures.threeEmployees(storeId, 2026, 50);

		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isCreated().expectHeader()
				.doesNotExist("Location").expectBody()
				.jsonPath("$.storeId").isEqualTo(storeId)
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(50)
				.jsonPath("$.publishedBy").isEqualTo("admin")
				.jsonPath("$.publishedAt").isEqualTo("2026-12-07T09:00:00Z")
				.jsonPath("$.notifiedEmployeeIds.length()").isEqualTo(3)
				.jsonPath("$.notifiedEmployeeIds").value(ids -> assertThat(strings(ids))
						.containsExactlyInAnyOrder(plan[0].employeeId(), plan[1].employeeId(), plan[2].employeeId()));

		assertThat(count("week_publications")).isEqualTo(1);
		assertThat(count("week_publication_employees")).isEqualTo(3);
		assertThat(snapshot(plan[0])).isEqualTo("8.00|1 09:00-13:00,1 17:00-21:00,2 09:00-13:00");
		assertThat(snapshot(plan[1])).isEqualTo("10.00|1 09:45-14:00");
	}

	@Test
	void anEmployeeWithoutShiftsIsPublishedWithAnEmptySnapshot() {
		var dani = fixtures.assignment(storeId, "Dani", "6.5", 2026, 50);

		publishExpecting(List.of(dani.employeeId()));

		assertThat(snapshot(dani)).isEqualTo("6.50|");
	}

	@Test
	void republishingWithoutChangesNotifiesNobodyAndKeepsASinglePublication() {
		var plan = fixtures.threeEmployees(storeId, 2026, 50);
		publishExpecting(List.of(plan[0].employeeId(), plan[1].employeeId(), plan[2].employeeId()));
		publishExpecting(List.of());
		var first = jdbc.queryForObject("select id::text from week_publications", String.class);

		publishExpecting(List.of());

		assertThat(count("week_publications")).isEqualTo(1);
		assertThat(jdbc.queryForObject("select id::text from week_publications", String.class)).isEqualTo(first);
		assertThat(count("week_publication_employees")).isEqualTo(3);
	}

	@Test
	void republishingNotifiesOnlyChangedAddedRemovedAndEmptiedEmployees() {
		var a = fixtures.assignment(storeId, "Alba", "8", 2026, 50);
		var aShift = fixtures.shift(a, 1, "09:00", "13:00");
		var b = fixtures.assignment(storeId, "Berta", "8", 2026, 50);
		fixtures.shift(b, 2, "09:00", "13:00");
		var d = fixtures.assignment(storeId, "Dora", "8", 2026, 50);
		fixtures.shift(d, 3, "09:00", "13:00");
		var e = fixtures.assignment(storeId, "Elsa", "8", 2026, 50);
		var eShift = fixtures.shift(e, 4, "09:00", "13:00");
		var f = fixtures.assignment(storeId, "Fran", "8", 2026, 50);
		fixtures.shift(f, 5, "09:00", "13:00");
		publishExpecting(List.of(a.employeeId(), b.employeeId(), d.employeeId(), e.employeeId(), f.employeeId()));

		jdbc.update("update shifts set start_time = '10:00' where id = ?::uuid", aShift);
		jdbc.update("update weekly_assignments set contracted_hours = 12 where id = ?::uuid", b.id());
		var c = fixtures.assignment(storeId, "Carla", "8", 2026, 50);
		fixtures.shift(c, 6, "09:00", "13:00");
		jdbc.update("delete from weekly_assignments where id = ?::uuid", d.id());
		jdbc.update("delete from shifts where id = ?::uuid", eShift);

		publishExpecting(List.of(a.employeeId(), b.employeeId(), c.employeeId(), d.employeeId(), e.employeeId()));

		assertThat(count("week_publication_employees")).isEqualTo(5);
		assertThat(snapshot(a)).isEqualTo("8.00|1 10:00-13:00");
		assertThat(snapshot(b)).isEqualTo("12.00|2 09:00-13:00");
		assertThat(snapshot(e)).isEqualTo("8.00|");
		publishExpecting(List.of());
	}

	@Test
	void aClosedWeekCannotBePublished() {
		fixtures.close(storeId, 2026, 43);

		client.post().uri(PUBLISH_URI, storeId, 2026, 43).exchange().expectStatus().isEqualTo(409).expectHeader()
				.contentTypeCompatibleWith("application/problem+json").expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_CLOSED")
				.jsonPath("$.storeId").isEqualTo(storeId)
				.jsonPath("$.year").isEqualTo(2026)
				.jsonPath("$.week").isEqualTo(43);
		assertThat(count("week_publications")).isZero();
	}

	@Test
	void anEndedWeekCannotBePublished() {
		fixtures.threeEmployees(storeId, 2026, 43);

		client.post().uri(PUBLISH_URI, storeId, 2026, 43).exchange().expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_ALREADY_ENDED")
				.jsonPath("$.storeId").isEqualTo(storeId)
				.jsonPath("$.week").isEqualTo(43);
		assertThat(count("week_publications")).isZero();
	}

	@Test
	void aWeekNeverPublishedWithoutAssignmentsCannotBePublished() {
		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isEqualTo(409).expectBody()
				.jsonPath("$.code").isEqualTo("WEEK_WITHOUT_ASSIGNMENTS");
		assertThat(count("week_publications")).isZero();
	}

	@Test
	void aPublishedWeekLeftWithoutAssignmentsCanBeRepublishedToNotifyTheRemoved() {
		var a = fixtures.assignment(storeId, "Alba", "8", 2026, 50);
		fixtures.shift(a, 1, "09:00", "13:00");
		publishExpecting(List.of(a.employeeId()));
		jdbc.update("delete from weekly_assignments where id = ?::uuid", a.id());

		publishExpecting(List.of(a.employeeId()));

		assertThat(count("week_publications")).isEqualTo(1);
		assertThat(count("week_publication_employees")).isZero();
		publishExpecting(List.of());
	}

	@Test
	void unknownStoreIs404AndInvalidWeekIs400() {
		client.post().uri(PUBLISH_URI, UUID.randomUUID(), 2026, 50).exchange().expectStatus().isNotFound();
		client.post().uri(PUBLISH_URI, storeId, 2025, 53).exchange().expectStatus().isBadRequest().expectBody()
				.jsonPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		client.mutate().defaultHeaders(h -> h.remove("Authorization")).build().post()
				.uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isUnauthorized();
	}

	@Test
	void deletingAnEmployeeOrAStoreWithoutAssignmentsIsNotBlockedByThePublication() {
		var a = fixtures.assignment(storeId, "Alba", "8", 2026, 50);
		var otherStore = fixtures.store("Norte");
		var b = fixtures.assignment(otherStore, "Berta", "8", 2026, 50);
		publishExpecting(List.of(a.employeeId()));
		client.post().uri(PUBLISH_URI, otherStore, 2026, 50).exchange().expectStatus().isCreated();
		jdbc.update("delete from weekly_assignments");

		client.delete().uri("/api/v1/employees/{id}", a.employeeId()).header("If-Match", "0").exchange()
				.expectStatus().isNoContent();
		client.delete().uri("/api/v1/stores/{id}", otherStore).header("If-Match", "0").exchange().expectStatus()
				.isNoContent();

		assertThat(count("week_publication_employees")).isEqualTo(0);
		assertThat(count("week_publications")).isEqualTo(1);
		assertThat(b.employeeId()).isNotNull();
	}

	@SuppressWarnings("unchecked")
	private static List<String> strings(Object ids) {
		return (List<String>) ids;
	}

	private String snapshot(WeekFixtures.Assignment assignment) {
		return jdbc.queryForObject("select contracted_hours || '|' || shifts from week_publication_employees "
				+ "where employee_id = ?::uuid", String.class, assignment.employeeId());
	}

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

}
