package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.frcalderon.shiftplanner.shared.infrastructure.config.SecurityConfig;
import com.frcalderon.shiftplanner.schedule.application.usecase.DeleteWeekScheduleUseCase;
import com.frcalderon.shiftplanner.schedule.application.usecase.GetWeekScheduleUseCase;
import com.frcalderon.shiftplanner.schedule.application.usecase.ReplaceWeekScheduleUseCase;
import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.exception.ScheduleConflictsWithShiftsException;
import com.frcalderon.shiftplanner.schedule.domain.exception.StoreScheduleNotFoundException;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@WebMvcTest(WeekScheduleController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, ScheduleRestMapperImpl.class })
class WeekScheduleControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";
	private static final String URI = "/api/v1/stores/{storeId}/schedules/{year}/{week}";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private GetWeekScheduleUseCase getWeekSchedule;

	@MockitoBean
	private ReplaceWeekScheduleUseCase replaceWeekSchedule;

	@MockitoBean
	private DeleteWeekScheduleUseCase deleteWeekSchedule;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	private static String body(String opensAt, String closesAt) {
		return "{\"days\":[" + IntStream.rangeClosed(1, 7).mapToObj(d -> d == 7
				? "{\"dayOfWeek\":7,\"closed\":true}"
				: "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"%s\",\"closesAt\":\"%s\"}".formatted(d, opensAt,
						closesAt)).collect(Collectors.joining(",")) + "]}";
	}

	private MvcTestResult put(int year, int weekNumber, String body) {
		return mvc.put().with(admin()).uri(URI, storeId, year, weekNumber).contentType(MediaType.APPLICATION_JSON).content(body)
				.exchange();
	}

	@Test
	void getReturnsYearWeekAndSevenDays() {
		var days = Arrays.stream(DayOfWeek.values()).map(d -> d == DayOfWeek.SUNDAY ? DayHours.closed(d)
				: DayHours.open(d, LocalTime.of(10, 0), LocalTime.of(14, 0))).toList();
		given(getWeekSchedule.get(storeId, week)).willReturn(new WeeklyHours(days));

		var result = mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.year").isEqualTo(2026);
		assertThat(result).bodyJson().extractingPath("$.week").isEqualTo(43);
		assertThat(result).bodyJson().extractingPath("$.days.length()").isEqualTo(7);
		assertThat(result).bodyJson().extractingPath("$.days[0].opensAt").isEqualTo("10:00");
	}

	@Test
	void getWithoutOverrideReturns404() {
		given(getWeekSchedule.get(storeId, week)).willThrow(new StoreScheduleNotFoundException(storeId, week));

		assertThat(mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange()).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void unknownStoreReturns404() {
		given(getWeekSchedule.get(storeId, week)).willThrow(new StoreNotFoundException(storeId));

		assertThat(mvc.get().with(admin()).uri(URI, storeId, 2026, 43).exchange()).hasStatus(404);
	}

	@Test
	void putWithInvalidBodyReportsBodyField() {
		var result = put(2026, 43, "{}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("days");
	}

	@Test
	void invalidIsoWeeksReturn400WithInvalidIsoWeekCode() {
		int[][] invalid = { { 2025, 53 }, { 2026, 0 }, { 2026, 54 } };
		for (int[] yw : invalid) {
			var result = mvc.get().with(admin()).uri(URI, storeId, yw[0], yw[1]).exchange();
			assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
			assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("week");
			assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		}
		assertThat(mvc.get().with(admin()).uri(URI, storeId, 0, 1).exchange()).hasStatus(400);
		verifyNoInteractions(getWeekSchedule);
	}

	@Test
	void nonNumericWeekReturns400() {
		assertThat(mvc.get().with(admin()).uri("/api/v1/stores/{storeId}/schedules/2026/abc", storeId).exchange()).hasStatus(400);
	}

	@Test
	void week53IsAcceptedInALongYear() {
		given(replaceWeekSchedule.replace(eq(storeId), eq(new IsoWeek(2026, 53)), any()))
				.willAnswer(i -> i.getArgument(2));

		var result = put(2026, 53, body("09:00", "18:00"));

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.week").isEqualTo(53);
	}

	@Test
	void putPassesTheParsedHoursAndReturnsThem() {
		given(replaceWeekSchedule.replace(eq(storeId), eq(week), any(WeeklyHours.class)))
				.willAnswer(i -> i.getArgument(2));

		var result = put(2026, 43, body("08:15", "20:45"));

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.days[2].closesAt").isEqualTo("20:45");
		verify(replaceWeekSchedule).replace(eq(storeId), eq(week), any(WeeklyHours.class));
	}

	@Test
	void putValidatesLikeDefaultHours() {
		var result = put(2026, 43, body("09:07", "18:00"));
		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("days[0].opensAt");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidTimeGranularity");

		result = put(2026, 43, body("18:00", "09:00"));
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidTimeRange");
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("days[0].closesAt");

		assertThat(put(2026, 43, "{\"days\":[]}")).hasStatus(400);
		verifyNoInteractions(replaceWeekSchedule);
	}

	@Test
	void putWithInvalidWeekReturns400BeforeValidatingTheBody() {
		var result = put(2025, 53, body("09:00", "18:00"));

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
	}

	@Test
	void putAndDeleteWithConflictingShiftsReturn409WithTheShiftIds() {
		var shiftId = UUID.randomUUID();
		given(replaceWeekSchedule.replace(eq(storeId), eq(week), any(WeeklyHours.class)))
				.willThrow(new ScheduleConflictsWithShiftsException(List.of(shiftId)));
		doThrow(new ScheduleConflictsWithShiftsException(List.of(shiftId))).when(deleteWeekSchedule)
				.delete(storeId, week);

		var put = put(2026, 43, body("08:15", "20:45"));
		var delete = mvc.delete().with(admin()).uri(URI, storeId, 2026, 43).exchange();

		for (var result : List.of(put, delete)) {
			assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
			assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("SCHEDULE_CONFLICTS_WITH_SHIFTS");
			assertThat(result).bodyJson().extractingPath("$.shiftIds").isEqualTo(List.of(shiftId.toString()));
		}
	}

	@Test
	void deleteReturns204() {
		var result = mvc.delete().with(admin()).uri(URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(204);
		verify(deleteWeekSchedule).delete(storeId, week);
	}

	@Test
	void deleteWithoutOverrideReturns404() {
		doThrow(new StoreScheduleNotFoundException(storeId, week)).when(deleteWeekSchedule).delete(storeId, week);

		assertThat(mvc.delete().with(admin()).uri(URI, storeId, 2026, 43).exchange()).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void requestWithoutTokenReturns401Problem() {
		var result = mvc.get().uri("/api/v1/stores/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70/schedules/2026/43").exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json")
				.hasHeader("WWW-Authenticate", "Bearer");
	}

}
