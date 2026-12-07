package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.UUID;

import java.time.DayOfWeek;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.frcalderon.shiftplanner.shared.infrastructure.config.SecurityConfig;
import com.frcalderon.shiftplanner.schedule.application.usecase.GetEffectiveScheduleUseCase;
import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@WebMvcTest(EffectiveScheduleController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, ScheduleRestMapperImpl.class })
class EffectiveScheduleControllerTest {

	private static final String URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/effective-schedule";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private GetEffectiveScheduleUseCase getEffectiveSchedule;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	@Test
	void returnsSourceAndSevenDays() {
		var days = Arrays.stream(DayOfWeek.values()).map(d -> d == DayOfWeek.SUNDAY ? DayHours.closed(d)
				: DayHours.open(d, LocalTime.of(9, 0), LocalTime.of(21, 0))).toList();
		given(getEffectiveSchedule.get(storeId, week))
				.willReturn(new EffectiveSchedule(week, EffectiveSchedule.Source.OVERRIDE, new WeeklyHours(days)));

		var result = mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.source").isEqualTo("OVERRIDE");
		assertThat(result).bodyJson().extractingPath("$.year").isEqualTo(2026);
		assertThat(result).bodyJson().extractingPath("$.week").isEqualTo(43);
		assertThat(result).bodyJson().extractingPath("$.days.length()").isEqualTo(7);
		assertThat(result).bodyJson().extractingPath("$.days[0].opensAt").isEqualTo("09:00");
		assertThat(result).bodyJson().extractingPath("$.days[6].closed").isEqualTo(true);
	}

	@Test
	void returnsDefaultSource() {
		given(getEffectiveSchedule.get(storeId, week))
				.willReturn(new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT, WeeklyHours.allClosed()));

		assertThat(mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange()).hasStatus(200).bodyJson()
				.extractingPath("$.source").isEqualTo("DEFAULT");
	}

	@Test
	void unknownStoreReturns404() {
		given(getEffectiveSchedule.get(storeId, week)).willThrow(new StoreNotFoundException(storeId));

		assertThat(mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange()).hasStatus(404)
				.hasContentType("application/problem+json");
	}

	@Test
	void invalidWeekReturns400() {
		var result = mvc.get().with(admin()).uri(URI, storeId, 2025, 53).exchange();

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		verifyNoInteractions(getEffectiveSchedule);
	}

	@Test
	void requestWithoutTokenReturns401Problem() {
		var result = mvc.get().uri("/api/v1/stores/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70/weeks/2026/43/effective-schedule").exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json")
				.hasHeader("WWW-Authenticate", "Bearer");
	}

}
