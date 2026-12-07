package com.frcalderon.shiftplanner.week.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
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
import com.frcalderon.shiftplanner.week.application.usecase.GetWeekOverviewUseCase;
import com.frcalderon.shiftplanner.week.domain.WeekOverview;

@WebMvcTest(WeekController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, WeekRestMapperImpl.class })
class WeekControllerTest {

	private static final String URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private GetWeekOverviewUseCase getWeekOverview;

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
				.willReturn(WeekOverview.of(storeId, schedule, List.of(entry)));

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

}
