package com.frcalderon.shiftplanner.week.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static com.frcalderon.shiftplanner.TestJwts.manager;
import static com.frcalderon.shiftplanner.TestJwts.withoutKnownRoles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.config.SecurityConfig;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.week.application.usecase.CloseWeekUseCase;
import com.frcalderon.shiftplanner.week.application.usecase.GetWeekOverviewUseCase;
import com.frcalderon.shiftplanner.week.application.usecase.PublishWeekUseCase;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;
import com.frcalderon.shiftplanner.week.domain.WeekPublication;
import com.frcalderon.shiftplanner.week.domain.WeekPublicationResult;
import com.frcalderon.shiftplanner.week.domain.exception.WeekAlreadyEndedException;
import com.frcalderon.shiftplanner.week.domain.exception.WeekWithoutAssignmentsException;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;
import com.frcalderon.shiftplanner.week.domain.WeekClosureResult;
import com.frcalderon.shiftplanner.week.domain.exception.WeekAlreadyClosedException;
import com.frcalderon.shiftplanner.week.domain.exception.WeekNotEndedException;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import java.time.Instant;
import com.frcalderon.shiftplanner.week.domain.WeekOverview;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;

@WebMvcTest(WeekController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, WeekRestMapperImpl.class })
class WeekControllerTest {

	private static final String URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}";
	private static final String CLOSE_URI = URI + "/close";
	private static final String PUBLISH_URI = URI + "/publish";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private GetWeekOverviewUseCase getWeekOverview;

	@MockitoBean
	private CloseWeekUseCase closeWeek;

	@MockitoBean
	private PublishWeekUseCase publishWeek;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	@Test
	void returnsTheWholeWeekWithTheClosureFieldsOfAnOpenWeek() {
		var assignment = new WeeklyAssignment(UUID.randomUUID(), storeId, UUID.randomUUID(), week,
				new BigDecimal("10"), new Audit(null, null, null, null, 3L));
		var shift = new Shift(UUID.randomUUID(), assignment.id(), DayOfWeek.MONDAY, LocalTime.of(9, 45),
				LocalTime.of(14, 0), new Audit(null, null, null, null, 0L));
		var entry = new WeekPlanEntry(assignment, "Ana", List.of(shift),
				new AssignmentHours(assignment.contractedHours(), new BigDecimal("4.25")));
		var schedule = new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT, WeeklyHours.allClosed());
		given(getWeekOverview.get(storeId, week))
				.willReturn(WeekOverview.of(storeId, schedule, List.of(entry), Optional.empty(), Optional.empty(), ids -> Map.of()));

		var result = mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(200);
		assertThat(result).bodyJson().extractingPath("$.storeId").isEqualTo(storeId.toString());
		assertThat(result).bodyJson().extractingPath("$.startDate").isEqualTo("2026-10-19");
		assertThat(result).bodyJson().extractingPath("$.endDate").isEqualTo("2026-10-25");
		assertThat(result).bodyJson().extractingPath("$.schedule.source").isEqualTo("DEFAULT");
		assertThat(result).bodyJson().extractingPath("$.schedule.days.length()").isEqualTo(7);
		assertThat(result).bodyJson().extractingPath("$.assignments[0].employeeName").isEqualTo("Ana");
		assertThat(result).bodyJson().extractingPath("$.assignments[0].difference").isEqualTo(-5.75);
		assertThat(result).bodyJson().extractingPath("$.assignments[0].daysOff").isEqualTo(6);
		assertThat(result).bodyJson().extractingPath("$.assignments[0].version").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.assignments[0].shifts[0].startTime").isEqualTo("09:45");
		assertThat(result).bodyJson().extractingPath("$.totals.days.length()").isEqualTo(7);
		assertThat(result).bodyJson().extractingPath("$.totals.days[0].plannedHours").isEqualTo(4.25);
		assertThat(result).bodyJson().extractingPath("$.closed").isEqualTo(false);
		assertThat(result).bodyJson().hasPath("$.closedAt");
		assertThat(result).bodyJson().extractingPath("$.closedAt").isNull();
		assertThat(result).bodyJson().extractingPath("$.closedBy").isNull();
		assertThat(result).bodyJson().extractingPath("$.published").isEqualTo(false);
		assertThat(result).bodyJson().hasPath("$.publishedAt");
		assertThat(result).bodyJson().extractingPath("$.publishedAt").isNull();
		assertThat(result).bodyJson().extractingPath("$.publishedBy").isNull();
		assertThat(result).bodyJson().extractingPath("$.changedSincePublication").isEqualTo(false);
		assertThat(result).bodyJson().extractingPath("$.removedEmployees.length()").isEqualTo(0);
		assertThat(result).bodyJson().extractingPath("$.assignments[0].changedSincePublication").isEqualTo(false);
	}

	@Test
	void aPublishedWeekWithPendingChangesShowsThemWithTheRemovedEmployees() {
		var assignment = new WeeklyAssignment(UUID.randomUUID(), storeId, UUID.randomUUID(), week,
				new BigDecimal("10"), new Audit(null, null, null, null, 0L));
		var entry = new WeekPlanEntry(assignment, "Ana", List.of(),
				new AssignmentHours(assignment.contractedHours(), new BigDecimal("0.00")));
		var removedId = UUID.randomUUID();
		var publication = new WeekPublication(UUID.randomUUID(), storeId, week,
				Instant.parse("2026-10-15T09:00:00Z"), "admin", List.of(
						new PublishedEmployee(removedId, new BigDecimal("5"), List.of())));
		var schedule = new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT, WeeklyHours.allClosed());
		given(getWeekOverview.get(storeId, week)).willReturn(WeekOverview.of(storeId, schedule, List.of(entry),
				Optional.empty(), Optional.of(publication), ids -> Map.of(removedId, "Marta")));

		var result = mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(200);
		assertThat(result).bodyJson().extractingPath("$.published").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.publishedAt").isEqualTo("2026-10-15T09:00:00Z");
		assertThat(result).bodyJson().extractingPath("$.publishedBy").isEqualTo("admin");
		assertThat(result).bodyJson().extractingPath("$.changedSincePublication").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.assignments[0].changedSincePublication").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.removedEmployees[0].employeeId")
				.isEqualTo(removedId.toString());
		assertThat(result).bodyJson().extractingPath("$.removedEmployees[0].employeeName").isEqualTo("Marta");
	}

	@Test
	void aClosedWeekOverviewShowsTheClosure() {
		var schedule = new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT, WeeklyHours.allClosed());
		var closure = new WeekClosure(UUID.randomUUID(), storeId, week, Instant.parse("2026-10-26T08:00:00Z"), "admin");
		given(getWeekOverview.get(storeId, week))
				.willReturn(WeekOverview.of(storeId, schedule, List.of(), Optional.of(closure), Optional.empty(), ids -> Map.of()));

		var result = mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(200);
		assertThat(result).bodyJson().extractingPath("$.closed").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.closedAt").isEqualTo("2026-10-26T08:00:00Z");
		assertThat(result).bodyJson().extractingPath("$.closedBy").isEqualTo("admin");
	}

	@Test
	void closingReturns201WithTheClosureAndItsMovements() {
		var employeeId = UUID.randomUUID();
		var closure = new WeekClosure(UUID.randomUUID(), storeId, week, Instant.parse("2026-10-26T08:00:00Z"), "admin");
		var movement = new BalanceMovement(UUID.randomUUID(), employeeId, new BigDecimal("-4.5"),
				BalanceMovementType.WEEK_CLOSURE, "Week closure 2026-W43", 2026, 43, storeId,
				Instant.parse("2026-10-26T08:00:00Z"), "admin");
		given(closeWeek.close(storeId, week)).willReturn(new WeekClosureResult(closure, List.of(movement)));

		var result = mvc.post().with(admin()).uri(CLOSE_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(201);
		assertThat(result).bodyJson().extractingPath("$.storeId").isEqualTo(storeId.toString());
		assertThat(result).bodyJson().extractingPath("$.year").isEqualTo(2026);
		assertThat(result).bodyJson().extractingPath("$.week").isEqualTo(43);
		assertThat(result).bodyJson().extractingPath("$.closedBy").isEqualTo("admin");
		assertThat(result).bodyJson().extractingPath("$.movements[0].hours").isEqualTo(-4.5);
		assertThat(result).bodyJson().extractingPath("$.movements[0].type").isEqualTo("WEEK_CLOSURE");
		assertThat(result).bodyJson().extractingPath("$.movements[0].employeeId").isEqualTo(employeeId.toString());
	}

	@Test
	void closingAlreadyClosedWeekReturns409() {
		given(closeWeek.close(storeId, week)).willThrow(new WeekAlreadyClosedException(storeId, week));

		var result = mvc.post().with(admin()).uri(CLOSE_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(409).hasContentType("application/problem+json");
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("WEEK_ALREADY_CLOSED");
		assertThat(result).bodyJson().extractingPath("$.storeId").isEqualTo(storeId.toString());
		assertThat(result).bodyJson().extractingPath("$.year").isEqualTo(2026);
		assertThat(result).bodyJson().extractingPath("$.week").isEqualTo(43);
	}

	@Test
	void closingAWeekThatHasNotEndedReturns409() {
		given(closeWeek.close(storeId, week)).willThrow(new WeekNotEndedException(storeId, week));

		var result = mvc.post().with(admin()).uri(CLOSE_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(409);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("WEEK_NOT_ENDED");
	}

	@Test
	void closingInUnknownStoreReturns404() {
		given(closeWeek.close(storeId, week)).willThrow(new StoreNotFoundException(storeId));

		assertThat(mvc.post().with(admin()).uri(CLOSE_URI, storeId, 2026, 43).exchange()).hasStatus(404);
	}

	@Test
	void closingAnInvalidWeekReturns400BeforeTouchingTheUseCase() {
		var result = mvc.post().with(admin()).uri(CLOSE_URI, storeId, 2025, 53).exchange();

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		verifyNoInteractions(closeWeek);
	}

	@Test
	void closingWithoutTokenReturns401() {
		var result = mvc.post().uri(CLOSE_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json");
		verifyNoInteractions(closeWeek);
	}

	@Test
	void unknownStoreReturns404() {
		given(getWeekOverview.get(storeId, week)).willThrow(new StoreNotFoundException(storeId));

		assertThat(mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange()).hasStatus(404)
				.hasContentType("application/problem+json");
	}

	@Test
	void invalidWeekReturns400BeforeTouchingTheUseCase() {
		var result = mvc.get().with(admin()).uri(URI, storeId, 2025, 53).exchange();

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		verifyNoInteractions(getWeekOverview);
	}

	@Test
	void requestWithoutTokenReturns401Problem() {
		var result = mvc.get().uri("/api/v1/stores/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70/weeks/2026/43").exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json")
				.hasHeader("WWW-Authenticate", "Bearer");
	}

	@Test
	void managerCannotCloseWeek() {
		var result = mvc.post().with(manager()).uri(CLOSE_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(closeWeek);
	}

	@Test
	void userWithoutKnownRolesCannotReadTheOverview() {
		var result = mvc.get().with(withoutKnownRoles()).uri(URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(getWeekOverview);
	}

	@Test
	void userWithoutKnownRolesCannotCloseWeek() {
		var result = mvc.post().with(withoutKnownRoles()).uri(CLOSE_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(closeWeek);
	}

	@Test
	void managerPassesTheRoleCheckOnTheOverview() {
		var status = mvc.get().with(manager()).uri(URI, storeId, 2026, 43).exchange().getResponse().getStatus();

		assertThat(status).isNotIn(401, 403);
		verify(getWeekOverview).get(eq(storeId), any());
	}

	@Test
	void publishingReturns201WithThePublicationAndTheNotifiedEmployees() {
		var notified = UUID.randomUUID();
		var publication = new WeekPublication(UUID.randomUUID(), storeId, week, Instant.parse("2026-10-19T08:00:00Z"),
				"laura", List.of());
		given(publishWeek.publish(storeId, week)).willReturn(new WeekPublicationResult(publication, List.of(notified)));

		var result = mvc.post().with(admin()).uri(PUBLISH_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(201);
		assertThat(result.getResponse().getHeader("Location")).isNull();
		assertThat(result).bodyJson().extractingPath("$.storeId").isEqualTo(storeId.toString());
		assertThat(result).bodyJson().extractingPath("$.year").isEqualTo(2026);
		assertThat(result).bodyJson().extractingPath("$.week").isEqualTo(43);
		assertThat(result).bodyJson().extractingPath("$.publishedAt").isEqualTo("2026-10-19T08:00:00Z");
		assertThat(result).bodyJson().extractingPath("$.publishedBy").isEqualTo("laura");
		assertThat(result).bodyJson().extractingPath("$.notifiedEmployeeIds[0]").isEqualTo(notified.toString());
	}

	@Test
	void publishingWithoutChangesReturnsAnEmptyList() {
		var publication = new WeekPublication(UUID.randomUUID(), storeId, week, Instant.parse("2026-10-19T08:00:00Z"),
				"laura", List.of());
		given(publishWeek.publish(storeId, week)).willReturn(new WeekPublicationResult(publication, List.of()));

		var result = mvc.post().with(admin()).uri(PUBLISH_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(201);
		assertThat(result).bodyJson().extractingPath("$.notifiedEmployeeIds.length()").isEqualTo(0);
	}

	@Test
	void publishingConflictsReturn409WithTheirCodes() {
		org.mockito.BDDMockito.willThrow(new WeekClosedException(storeId, week)).given(publishWeek).publish(storeId, week);
		var closed = mvc.post().with(admin()).uri(PUBLISH_URI, storeId, 2026, 43).exchange();
		assertThat(closed).hasStatus(409).hasContentType("application/problem+json");
		assertThat(closed).bodyJson().extractingPath("$.code").isEqualTo("WEEK_CLOSED");

		org.mockito.BDDMockito.willThrow(new WeekAlreadyEndedException(storeId, week)).given(publishWeek).publish(storeId, week);
		var ended = mvc.post().with(admin()).uri(PUBLISH_URI, storeId, 2026, 43).exchange();
		assertThat(ended).hasStatus(409);
		assertThat(ended).bodyJson().extractingPath("$.code").isEqualTo("WEEK_ALREADY_ENDED");
		assertThat(ended).bodyJson().extractingPath("$.storeId").isEqualTo(storeId.toString());
		assertThat(ended).bodyJson().extractingPath("$.year").isEqualTo(2026);
		assertThat(ended).bodyJson().extractingPath("$.week").isEqualTo(43);

		org.mockito.BDDMockito.willThrow(new WeekWithoutAssignmentsException(storeId, week)).given(publishWeek).publish(storeId, week);
		var empty = mvc.post().with(admin()).uri(PUBLISH_URI, storeId, 2026, 43).exchange();
		assertThat(empty).hasStatus(409);
		assertThat(empty).bodyJson().extractingPath("$.code").isEqualTo("WEEK_WITHOUT_ASSIGNMENTS");
	}

	@Test
	void publishingInUnknownStoreReturns404() {
		given(publishWeek.publish(storeId, week)).willThrow(new StoreNotFoundException(storeId));

		assertThat(mvc.post().with(admin()).uri(PUBLISH_URI, storeId, 2026, 43).exchange()).hasStatus(404)
				.hasContentType("application/problem+json");
	}

	@Test
	void publishingAnInvalidWeekReturns400BeforeTouchingTheUseCase() {
		var result = mvc.post().with(admin()).uri(PUBLISH_URI, storeId, 2025, 53).exchange();

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		verifyNoInteractions(publishWeek);
	}

	@Test
	void publishingWithoutTokenReturns401() {
		var result = mvc.post().uri(PUBLISH_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json");
		verifyNoInteractions(publishWeek);
	}

	@Test
	void userWithoutKnownRolesCannotPublish() {
		var result = mvc.post().with(withoutKnownRoles()).uri(PUBLISH_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(publishWeek);
	}

	@Test
	void managerCanPublish() {
		var publication = new WeekPublication(UUID.randomUUID(), storeId, week, Instant.parse("2026-10-19T08:00:00Z"),
				"marta", List.of());
		given(publishWeek.publish(storeId, week)).willReturn(new WeekPublicationResult(publication, List.of()));

		assertThat(mvc.post().with(manager()).uri(PUBLISH_URI, storeId, 2026, 43).exchange()).hasStatus(201);
	}

}
