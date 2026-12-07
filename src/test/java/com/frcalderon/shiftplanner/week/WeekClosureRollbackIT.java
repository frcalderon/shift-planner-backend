package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;
import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(FixedClockConfig.class)
class WeekClosureRollbackIT {

	private static final String CLOSE_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/close";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	@MockitoSpyBean
	private WeekClosureRepository closures;

	@MockitoSpyBean
	private ApplyBalanceMovementUseCase applyMovement;

	private WeekFixtures fixtures;
	private String storeId;
	private WeekFixtures.Assignment[] plan;

	@BeforeEach
	void cleanAndCreateWeek() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		fixtures = new WeekFixtures(client);
		jdbc.execute("truncate table stores, employees cascade");
		storeId = fixtures.store("Centro");
		plan = fixtures.threeEmployees(storeId, 2026, 43);
	}

	@Test
	void failureSavingTheClosureAfterApplyingTheMovementsPersistsNothing() {
		doThrow(new IllegalStateException("boom")).when(closures).save(any());

		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().is5xxServerError();

		assertNothingPersisted();
	}

	@Test
	void failureApplyingALaterMovementRollsBackTheEarlierOnes() {
		doCallRealMethod().doThrow(new IllegalStateException("boom")).when(applyMovement).apply(any());

		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().is5xxServerError();

		assertNothingPersisted();
	}

	@Test
	void theWeekCanBeClosedOnceTheFailureIsGone() {
		doThrow(new IllegalStateException("boom")).when(closures).save(any());
		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().is5xxServerError();
		org.mockito.Mockito.reset(closures);

		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isCreated();

		assertThat(count("balance_movements")).isEqualTo(2);
		assertThat(count("week_closures")).isEqualTo(1);
	}

	private void assertNothingPersisted() {
		assertThat(count("balance_movements")).isZero();
		assertThat(count("week_closures")).isZero();
		for (var assignment : plan) {
			client.get().uri("/api/v1/employees/{id}", assignment.employeeId()).exchange().expectStatus().isOk()
					.expectBody().jsonPath("$.currentBalance").isEqualTo(0.0);
		}
	}

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

}
