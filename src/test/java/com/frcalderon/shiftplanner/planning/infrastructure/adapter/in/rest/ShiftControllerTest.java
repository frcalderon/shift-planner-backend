package com.frcalderon.shiftplanner.planning.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.frcalderon.shiftplanner.planning.application.usecase.CreateShiftUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.DeleteShiftUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.GetShiftUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.ListAssignmentShiftsUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.UpdateShiftUseCase;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.exception.InvalidShiftException;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftOutsideStoreHoursException;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftOverlapException;
import com.frcalderon.shiftplanner.planning.domain.exception.StoreClosedException;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.infrastructure.config.SecurityConfig;

@WebMvcTest(ShiftController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, ShiftRestMapperImpl.class })
class ShiftControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";
	private static final String SHIFT_URI = "/api/v1/shifts/{id}";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private CreateShiftUseCase createShift;

	@MockitoBean
	private ListAssignmentShiftsUseCase listShifts;

	@MockitoBean
	private GetShiftUseCase getShift;

	@MockitoBean
	private UpdateShiftUseCase updateShift;

	@MockitoBean
	private DeleteShiftUseCase deleteShift;

	private final UUID assignmentId = UUID.randomUUID();
	private final Shift shift = new Shift(UUID.randomUUID(), assignmentId, DayOfWeek.MONDAY, LocalTime.of(9, 45),
			LocalTime.of(14, 0), new Audit(Instant.parse("2026-10-19T10:00:00Z"), "system",
					Instant.parse("2026-10-19T11:30:00Z"), "system", 0L));

	private static String body(UUID assignmentId, Object day, String start, String end) {
		return "{" + (assignmentId == null ? "" : "\"assignmentId\":\"" + assignmentId + "\",")
				+ "\"dayOfWeek\":" + day + ",\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\"}";
	}

	private MvcTestResult post(String body) {
		return mvc.post().with(admin()).uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON).content(body).exchange();
	}

	private MvcTestResult put(String ifMatch, String body) {
		var request = mvc.put().with(admin()).uri(SHIFT_URI, shift.id()).contentType(MediaType.APPLICATION_JSON).content(body);
		return (ifMatch == null ? request : request.header("If-Match", ifMatch)).exchange();
	}

	@Test
	void requestsWithoutTokenReturn401() {
		var result = mvc.get().uri(SHIFT_URI, shift.id()).exchange();

		assertThat(result).hasStatus(401).hasContentType(PROBLEM_JSON);
		assertThat(mvc.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.content(body(assignmentId, 1, "09:00", "13:00")).exchange()).hasStatus(401);
		assertThat(mvc.delete().uri(SHIFT_URI, shift.id()).header("If-Match", "0").exchange()).hasStatus(401);
		verifyNoInteractions(getShift, createShift, deleteShift);
	}

	@Test
	void postCreatesAndRendersTimesAsHHmm() {
		given(createShift.create(assignmentId, DayOfWeek.MONDAY, LocalTime.of(9, 45), LocalTime.of(14, 0)))
				.willReturn(shift);

		var result = post(body(assignmentId, 1, "09:45", "14:00"));

		assertThat(result).hasStatus(201);
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(shift.id().toString());
		assertThat(result).bodyJson().extractingPath("$.assignmentId").isEqualTo(assignmentId.toString());
		assertThat(result).bodyJson().extractingPath("$.dayOfWeek").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.startTime").isEqualTo("09:45");
		assertThat(result).bodyJson().extractingPath("$.endTime").isEqualTo("14:00");
		assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(0);
	}

	@Test
	void postWithInvalidFormatReturns400() {
		for (var time : new String[] { "9:00", "09:00:00", "25:00", "abc", "09.00" }) {
			var result = post(body(assignmentId, 1, time, "18:00"));
			assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
			assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("startTime");
			assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidTimeFormat");
		}
		verifyNoInteractions(createShift);
	}

	@Test
	void postWithDayOutOfRangeReturns400() {
		for (var day : new int[] { 0, 8, -1 }) {
			assertThat(post(body(assignmentId, day, "09:00", "18:00"))).hasStatus(400);
		}
		verifyNoInteractions(createShift);
	}

	@Test
	void postWithMissingFieldsReturns400() {
		var result = post("{}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors.length()").isEqualTo(4);
		verifyNoInteractions(createShift);
	}

	@Test
	void postWithDomainErrorsReturns400WithFieldAndCode() {
		given(createShift.create(any(), any(), any(), any()))
				.willThrow(new InvalidShiftException("endTime", "InvalidTimeRange", "endTime must be after startTime"));

		var result = post(body(assignmentId, 1, "18:00", "09:00"));

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("endTime");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidTimeRange");
	}

	@Test
	void postWithUnknownAssignmentReturns404() {
		given(createShift.create(any(), any(), any(), any())).willThrow(new AssignmentNotFoundException(assignmentId));

		assertThat(post(body(assignmentId, 1, "09:00", "18:00"))).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void postOnAClosedDayReturns409() {
		given(createShift.create(any(), any(), any(), any())).willThrow(new StoreClosedException(DayOfWeek.SUNDAY));

		var result = post(body(assignmentId, 7, "09:00", "13:00"));

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("STORE_CLOSED");
		assertThat(result).bodyJson().extractingPath("$.dayOfWeek").isEqualTo(7);
	}

	@Test
	void putOutsideStoreHoursReturns409WithTheOpeningHours() {
		given(updateShift.update(any(), anyLong(), any(), any(), any())).willThrow(
				new ShiftOutsideStoreHoursException(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(21, 0)));

		var result = put("0", "{\"dayOfWeek\":1,\"startTime\":\"07:00\",\"endTime\":\"10:00\"}");

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("SHIFT_OUTSIDE_STORE_HOURS");
		assertThat(result).bodyJson().extractingPath("$.opensAt").isEqualTo("09:00");
		assertThat(result).bodyJson().extractingPath("$.closesAt").isEqualTo("21:00");
	}

	@Test
	void postWithAnOverlapReturns409WithTheConflictingShiftId() {
		var storeId = UUID.randomUUID();
		var conflicting = UUID.randomUUID();
		given(createShift.create(any(), any(), any(), any())).willThrow(new ShiftOverlapException(other(conflicting), storeId, "Centro"));

		var result = post(body(assignmentId, 1, "09:00", "18:00"));

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("SHIFT_OVERLAP");
		assertThat(result).bodyJson().extractingPath("$.conflictingShiftId").isEqualTo(conflicting.toString());
		assertThat(result).bodyJson().extractingPath("$.conflictingStoreId").isEqualTo(storeId.toString());
		assertThat(result).bodyJson().extractingPath("$.conflictingStoreName").isEqualTo("Centro");
		assertThat(result).bodyJson().extractingPath("$.conflictingDayOfWeek").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.conflictingStartTime").isEqualTo("10:00");
		assertThat(result).bodyJson().extractingPath("$.conflictingEndTime").isEqualTo("12:30");
		assertThat(result).bodyJson().extractingPath("$.conflictingStoreHidden").isEqualTo(false);
	}

	@Test
	void putWithAnOverlapReturns409() {
		var conflicting = UUID.randomUUID();
		given(updateShift.update(any(), anyLong(), any(), any(), any())).willThrow(new ShiftOverlapException(other(conflicting), null, null));

		var result = put("0", "{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"15:30\"}");

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("SHIFT_OVERLAP");
		assertThat(result).bodyJson().extractingPath("$.conflictingShiftId").isEqualTo(conflicting.toString());
		assertThat(result).bodyJson().extractingPath("$.conflictingDayOfWeek").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.conflictingStoreHidden").isEqualTo(true);
		assertThat(result).bodyJson().doesNotHavePath("$.conflictingStoreId");
		assertThat(result).bodyJson().doesNotHavePath("$.conflictingStoreName");
	}

	private Shift other(UUID id) {
		return new Shift(id, UUID.randomUUID(), DayOfWeek.WEDNESDAY, LocalTime.of(10, 0), LocalTime.of(12, 30), null);
	}

	@Test
	void listReturnsTheItems() {
		given(listShifts.list(assignmentId)).willReturn(List.of(shift));

		var result = mvc.get().with(admin()).uri("/api/v1/assignments/{id}/shifts", assignmentId).exchange();

		assertThat(result).hasStatus(200);
		assertThat(result).bodyJson().extractingPath("$.items.length()").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.items[0].startTime").isEqualTo("09:45");
	}

	@Test
	void listWithUnknownAssignmentReturns404() {
		given(listShifts.list(assignmentId)).willThrow(new AssignmentNotFoundException(assignmentId));

		assertThat(mvc.get().with(admin()).uri("/api/v1/assignments/{id}/shifts", assignmentId).exchange()).hasStatus(404);
	}

	@Test
	void getReturnsOrReports404() {
		given(getShift.get(shift.id())).willReturn(shift);

		assertThat(mvc.get().with(admin()).uri(SHIFT_URI, shift.id()).exchange()).hasStatus(200);

		var missing = UUID.randomUUID();
		given(getShift.get(missing)).willThrow(new ShiftNotFoundException(missing));
		assertThat(mvc.get().with(admin()).uri(SHIFT_URI, missing).exchange()).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void putPassesTheVersionAndTheParsedValues() {
		given(updateShift.update(shift.id(), 3L, DayOfWeek.TUESDAY, LocalTime.of(10, 0), LocalTime.of(15, 30)))
				.willReturn(shift);

		var result = put("3", "{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"15:30\"}");

		assertThat(result).hasStatus(200);
		verify(updateShift).update(shift.id(), 3L, DayOfWeek.TUESDAY, LocalTime.of(10, 0), LocalTime.of(15, 30));
	}

	@Test
	void putIgnoresAnAssignmentIdInTheBody() {
		given(updateShift.update(eq(shift.id()), eq(0L), any(), any(), any())).willReturn(shift);

		var result = put("0", body(UUID.randomUUID(), 2, "10:00", "15:30"));

		assertThat(result).hasStatus(200);
	}

	@Test
	void putWithoutIfMatchReturns428() {
		assertThat(put(null, "{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"15:30\"}"))
				.hasStatus(428).hasContentType(PROBLEM_JSON);
		verifyNoInteractions(updateShift);
	}

	@Test
	void nonNumericIfMatchReturns400() {
		for (var value : new String[] { "abc", "-1", "\"0\"" }) {
			assertThat(put(value, "{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"15:30\"}")).hasStatus(400);
			assertThat(mvc.delete().with(admin()).uri(SHIFT_URI, shift.id()).header("If-Match", value).exchange()).hasStatus(400);
		}
		verifyNoInteractions(updateShift, deleteShift);
	}

	@Test
	void putWithStaleVersionReturns412() {
		given(updateShift.update(eq(shift.id()), anyLong(), any(), any(), any()))
				.willThrow(new OptimisticLockingFailureException("stale"));

		assertThat(put("0", "{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"15:30\"}"))
				.hasStatus(412).hasContentType(PROBLEM_JSON);
	}

	@Test
	void putWithInvalidFormatReturns400() {
		var result = put("0", "{\"dayOfWeek\":2,\"startTime\":\"10:00\",\"endTime\":\"3pm\"}");

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("endTime");
	}

	@Test
	void putWithoutFieldsReportsEachMissingRequestField() {
		var result = put("0", "{}");

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors.length()").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field")
				.asList().containsExactlyInAnyOrder("dayOfWeek", "startTime", "endTime");
		verifyNoInteractions(updateShift);
	}

	@Test
	void deleteReturns204AndHandlesMissingStaleAndMissingHeader() {
		assertThat(mvc.delete().with(admin()).uri(SHIFT_URI, shift.id()).header("If-Match", "4").exchange()).hasStatus(204);
		verify(deleteShift).delete(shift.id(), 4L);

		assertThat(mvc.delete().with(admin()).uri(SHIFT_URI, shift.id()).exchange()).hasStatus(428);

		doThrow(new OptimisticLockingFailureException("stale")).when(deleteShift).delete(shift.id(), 0L);
		assertThat(mvc.delete().with(admin()).uri(SHIFT_URI, shift.id()).header("If-Match", "0").exchange()).hasStatus(412);

		doThrow(new ShiftNotFoundException(shift.id())).when(deleteShift).delete(shift.id(), 1L);
		assertThat(mvc.delete().with(admin()).uri(SHIFT_URI, shift.id()).header("If-Match", "1").exchange()).hasStatus(404);
	}

}
