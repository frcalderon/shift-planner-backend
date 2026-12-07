package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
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
import com.frcalderon.shiftplanner.schedule.application.usecase.GetDefaultHoursUseCase;
import com.frcalderon.shiftplanner.schedule.application.usecase.ReplaceDefaultHoursUseCase;
import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.exception.ScheduleConflictsWithShiftsException;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@WebMvcTest(DefaultHoursController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, ScheduleRestMapperImpl.class })
class DefaultHoursControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private GetDefaultHoursUseCase getDefaultHours;

	@MockitoBean
	private ReplaceDefaultHoursUseCase replaceDefaultHours;

	private final UUID storeId = UUID.randomUUID();

	private static String day(int day, String opensAt, String closesAt) {
		boolean closed = opensAt == null;
		return "{\"dayOfWeek\":%d,\"closed\":%s,\"opensAt\":%s,\"closesAt\":%s}".formatted(day, closed,
				opensAt == null ? "null" : "\"" + opensAt + "\"", closesAt == null ? "null" : "\"" + closesAt + "\"");
	}

	private static String week(int count, String opensAt, String closesAt) {
		return "{\"days\":[" + IntStream.rangeClosed(1, count).mapToObj(d -> day(d, opensAt, closesAt))
				.collect(Collectors.joining(",")) + "]}";
	}

	private MvcTestResult put(String body) {
		return mvc.put().with(admin()).uri("/api/v1/stores/{storeId}/default-hours", storeId)
				.contentType(MediaType.APPLICATION_JSON).content(body).exchange();
	}

	@Test
	void getReturnsTheSevenDaysWithFormattedTimes() {
		var days = Arrays.stream(DayOfWeek.values()).map(d -> d == DayOfWeek.SUNDAY ? DayHours.closed(d)
				: DayHours.open(d, LocalTime.of(9, 0), LocalTime.of(21, 30))).toList();
		given(getDefaultHours.get(storeId)).willReturn(new WeeklyHours(days));

		var result = mvc.get().with(admin()).uri("/api/v1/stores/{storeId}/default-hours", storeId).exchange();

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.days.length()").isEqualTo(7);
		assertThat(result).bodyJson().extractingPath("$.days[0].opensAt").isEqualTo("09:00");
		assertThat(result).bodyJson().extractingPath("$.days[0].closesAt").isEqualTo("21:30");
		assertThat(result).bodyJson().extractingPath("$.days[6].closed").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.days[6].opensAt").isNull();
	}

	@Test
	void getUnknownStoreReturns404() {
		given(getDefaultHours.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThat(mvc.get().with(admin()).uri("/api/v1/stores/{storeId}/default-hours", storeId).exchange())
				.hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void getWithInvalidStoreIdReturns400() {
		assertThat(mvc.get().with(admin()).uri("/api/v1/stores/not-a-uuid/default-hours").exchange()).hasStatus(400);
	}

	@Test
	void putPassesTheParsedHoursAndReturnsThem() {
		given(replaceDefaultHours.replace(eq(storeId), any(WeeklyHours.class))).willAnswer(i -> i.getArgument(1));

		var result = put(week(7, "08:15", "20:45"));

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.days[3].opensAt").isEqualTo("08:15");
		var captor = org.mockito.ArgumentCaptor.forClass(WeeklyHours.class);
		verify(replaceDefaultHours).replace(eq(storeId), captor.capture());
		assertThat(captor.getValue().days().get(0)).isEqualTo(
				DayHours.open(DayOfWeek.MONDAY, LocalTime.of(8, 15), LocalTime.of(20, 45)));
	}

	@Test
	void putWithConflictingShiftsReturns409WithTheShiftIds() {
		var shiftId = UUID.randomUUID();
		given(replaceDefaultHours.replace(eq(storeId), any()))
				.willThrow(new ScheduleConflictsWithShiftsException(List.of(shiftId)));

		var result = put(week(7, "08:15", "20:45"));

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("SCHEDULE_CONFLICTS_WITH_SHIFTS");
		assertThat(result).bodyJson().extractingPath("$.shiftIds").isEqualTo(List.of(shiftId.toString()));
	}

	@Test
	void putUnknownStoreReturns404() {
		given(replaceDefaultHours.replace(eq(storeId), any())).willThrow(new StoreNotFoundException(storeId));

		assertThat(put(week(7, "09:00", "18:00"))).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void putWithSixOrEightDaysReturnsInvalidDayCount() {
		var eight = week(7, "09:00", "18:00").replace("]}", "," + day(1, "09:00", "18:00") + "]}");
		for (String body : new String[] { week(6, "09:00", "18:00"), eight }) {
			var result = put(body);
			assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
			assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("days");
			assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidDayCount");
		}
		verifyNoInteractions(replaceDefaultHours);
	}

	@Test
	void putReportsFieldAndCodeOfDomainViolations() {
		var body = "{\"days\":[" + day(1, "09:00", "18:00") + "," + day(2, "09:07", "18:00") + "," + day(3, "09:00", "18:00")
				+ "," + day(4, "09:00", "18:00") + "," + day(5, "09:00", "18:00") + "," + day(6, "09:00", "18:00")
				+ "," + day(7, "09:00", "18:00") + "]}";

		var result = put(body);

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("days[1].opensAt");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidTimeGranularity");
		assertThat(result).bodyJson().extractingPath("$.errors[0].message").isNotNull();
	}

	@Test
	void putRejectsMalformedTimeFormat() {
		for (String time : new String[] { "9:00", "09:00:00", "24:00", "abc" }) {
			var result = put(week(7, time, "23:45"));
			assertThat(result).hasStatus(400);
			assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidTimeFormat");
			assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("days[0].opensAt");
		}
	}

	@Test
	void putRejectsClosedDayWithHoursAndOpenDayWithoutHours() {
		var closedWithHours = week(7, "09:00", "18:00").replaceFirst("\"closed\":false", "\"closed\":true");
		var result = put(closedWithHours);
		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("UnexpectedTime");

		var openWithoutHours = week(7, "09:00", "18:00").replaceFirst("\"opensAt\":\"09:00\"", "\"opensAt\":null");
		result = put(openWithoutHours);
		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Required");
	}

	@Test
	void putRejectsOutOfRangeDayOfWeekAndMissingFields() {
		var result = put(week(7, "09:00", "18:00").replaceFirst("\"dayOfWeek\":1", "\"dayOfWeek\":9"));
		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("days[0].dayOfWeek");

		assertThat(put("{}")).hasStatus(400);
		assertThat(put("{\"days\":[{\"closed\":true}]}")).hasStatus(400);
	}

	@Test
	void putRejectsMalformedBody() {
		assertThat(put("{not json")).hasStatus(400).hasContentType(PROBLEM_JSON);
	}

	@Test
	void requestWithoutTokenReturns401Problem() {
		var result = mvc.get().uri("/api/v1/stores/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70/default-hours").exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json")
				.hasHeader("WWW-Authenticate", "Bearer");
	}

}
