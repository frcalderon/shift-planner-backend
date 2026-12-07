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

import java.math.BigDecimal;
import java.time.Instant;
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

import com.frcalderon.shiftplanner.shared.infrastructure.config.SecurityConfig;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.planning.application.usecase.CreateAssignmentUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.DeleteAssignmentUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.GetAssignmentHoursUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.ListWeekAssignmentsUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.UpdateAssignmentUseCase;
import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.exception.EmployeeAlreadyAssignedException;
import com.frcalderon.shiftplanner.planning.domain.exception.InvalidAssignmentException;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@WebMvcTest(AssignmentController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, PlanningRestMapperImpl.class })
class AssignmentControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";
	private static final String WEEK_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/assignments";
	private static final String ASSIGNMENT_URI = "/api/v1/assignments/{id}";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private CreateAssignmentUseCase createAssignment;

	@MockitoBean
	private ListWeekAssignmentsUseCase listWeekAssignments;

	@MockitoBean
	private UpdateAssignmentUseCase updateAssignment;

	@MockitoBean
	private DeleteAssignmentUseCase deleteAssignment;

	@MockitoBean
	private GetAssignmentHoursUseCase getAssignmentHours;

	private final UUID storeId = UUID.randomUUID();
	private final UUID employeeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);
	private final WeeklyAssignment assignment = new WeeklyAssignment(UUID.randomUUID(), storeId, employeeId, week,
			new BigDecimal("30.00"), new Audit(Instant.parse("2026-10-19T10:00:00Z"), "system",
					Instant.parse("2026-10-19T11:30:00Z"), "system", 0L));

	private org.springframework.test.web.servlet.assertj.MvcTestResult post(String body) {
		return mvc.post().with(admin()).uri(WEEK_URI, storeId, 2026, 43).contentType(MediaType.APPLICATION_JSON).content(body)
				.exchange();
	}

	@Test
	void postCreatesAndReturns201() {
		given(createAssignment.create(storeId, week, employeeId, new BigDecimal("30"))).willReturn(assignment);

		var result = post("{\"employeeId\":\"" + employeeId + "\",\"contractedHours\":30}");

		assertThat(result).hasStatus(201);
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(assignment.id().toString());
		assertThat(result).bodyJson().extractingPath("$.year").isEqualTo(2026);
		assertThat(result).bodyJson().extractingPath("$.week").isEqualTo(43);
		assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(0);
		assertThat(result).bodyJson().extractingPath("$.contractedHours").isEqualTo(30.0);
	}

	@Test
	void postWithoutHoursPassesNullSoTheDefaultApplies() {
		given(createAssignment.create(storeId, week, employeeId, null)).willReturn(assignment);

		assertThat(post("{\"employeeId\":\"" + employeeId + "\"}")).hasStatus(201);
		verify(createAssignment).create(storeId, week, employeeId, null);
	}

	@Test
	void postWithoutEmployeeReturns400() {
		var result = post("{}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("employeeId");
		verifyNoInteractions(createAssignment);
	}

	@Test
	void postWithInvalidHoursReturns400WithFieldAndCode() {
		given(createAssignment.create(any(), any(), any(), eq(new BigDecimal("1.234"))))
				.willThrow(new InvalidAssignmentException("contractedHours", "Scale", "too many decimals"));

		var result = post("{\"employeeId\":\"" + employeeId + "\",\"contractedHours\":1.234}");

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("contractedHours");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Scale");
	}

	@Test
	void postWithHoursOutOfRangeReturns400() {
		assertThat(post("{\"employeeId\":\"" + employeeId + "\",\"contractedHours\":169}")).hasStatus(400);
		assertThat(post("{\"employeeId\":\"" + employeeId + "\",\"contractedHours\":-1}")).hasStatus(400);
		verifyNoInteractions(createAssignment);
	}

	@Test
	void invalidIsoWeekReturns400BeforeCallingTheUseCase() {
		var result = mvc.post().with(admin()).uri(WEEK_URI, storeId, 2025, 53).contentType(MediaType.APPLICATION_JSON)
				.content("{\"employeeId\":\"" + employeeId + "\"}").exchange();

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("InvalidIsoWeek");
		assertThat(mvc.get().with(admin()).uri(WEEK_URI, storeId, 2026, 54).exchange()).hasStatus(400);
		verifyNoInteractions(createAssignment, listWeekAssignments);
	}

	@Test
	void postWithUnknownStoreOrEmployeeReturns404() {
		given(createAssignment.create(any(), any(), any(), any())).willThrow(new StoreNotFoundException(storeId));
		assertThat(post("{\"employeeId\":\"" + employeeId + "\"}")).hasStatus(404).hasContentType(PROBLEM_JSON);

		doThrow(new EmployeeNotFoundException(employeeId)).when(createAssignment).create(any(), any(), any(), any());
		assertThat(post("{\"employeeId\":\"" + employeeId + "\"}")).hasStatus(404);
	}

	@Test
	void postDuplicateReturns409WithCodeAndEmployeeId() {
		given(createAssignment.create(any(), any(), any(), any()))
				.willThrow(new EmployeeAlreadyAssignedException(employeeId));

		var result = post("{\"employeeId\":\"" + employeeId + "\"}");

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("EMPLOYEE_ALREADY_ASSIGNED");
		assertThat(result).bodyJson().extractingPath("$.employeeId").isEqualTo(employeeId.toString());
	}

	@Test
	void getListsTheItems() {
		given(listWeekAssignments.list(storeId, week))
				.willReturn(List.of(new ListWeekAssignmentsUseCase.Item(assignment, "Ana")));

		var result = mvc.get().with(admin()).uri(WEEK_URI, storeId, 2026, 43).exchange();

		assertThat(result).hasStatus(200);
		assertThat(result).bodyJson().extractingPath("$.items.length()").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.items[0].employeeName").isEqualTo("Ana");
		assertThat(result).bodyJson().extractingPath("$.items[0].year").isEqualTo(2026);
		assertThat(result).bodyJson().extractingPath("$.items[0].contractedHours").isEqualTo(30.0);
	}

	@Test
	void getWithUnknownStoreReturns404() {
		given(listWeekAssignments.list(storeId, week)).willThrow(new StoreNotFoundException(storeId));

		assertThat(mvc.get().with(admin()).uri(WEEK_URI, storeId, 2026, 43).exchange()).hasStatus(404);
	}

	@Test
	void putPassesTheVersionAndReturnsTheAssignment() {
		given(updateAssignment.update(assignment.id(), 3L, new BigDecimal("24"))).willReturn(assignment);

		var result = mvc.put().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", "3")
				.contentType(MediaType.APPLICATION_JSON).content("{\"contractedHours\":24}").exchange();

		assertThat(result).hasStatus(200);
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(assignment.id().toString());
	}

	@Test
	void putWithoutIfMatchReturns428() {
		var result = mvc.put().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"contractedHours\":24}").exchange();

		assertThat(result).hasStatus(428).hasContentType(PROBLEM_JSON);
		verifyNoInteractions(updateAssignment);
	}

	@Test
	void nonNumericIfMatchReturns400() {
		for (var value : new String[] { "abc", "-1", "\"0\"", "1.5" }) {
			assertThat(mvc.put().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", value)
					.contentType(MediaType.APPLICATION_JSON).content("{\"contractedHours\":24}").exchange())
					.hasStatus(400);
			assertThat(mvc.delete().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", value).exchange())
					.hasStatus(400);
		}
		verifyNoInteractions(updateAssignment, deleteAssignment);
	}

	@Test
	void putWithoutHoursReturns400() {
		var result = mvc.put().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).content("{}").exchange();

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("NotNull");
		verifyNoInteractions(updateAssignment);
	}

	@Test
	void putWithStaleVersionReturns412() {
		given(updateAssignment.update(eq(assignment.id()), anyLong(), any()))
				.willThrow(new OptimisticLockingFailureException("stale"));

		var result = mvc.put().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).content("{\"contractedHours\":24}").exchange();

		assertThat(result).hasStatus(412).hasContentType(PROBLEM_JSON);
	}

	@Test
	void putOfAMissingAssignmentReturns404() {
		given(updateAssignment.update(eq(assignment.id()), anyLong(), any()))
				.willThrow(new AssignmentNotFoundException(assignment.id()));

		var result = mvc.put().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON).content("{\"contractedHours\":24}").exchange();

		assertThat(result).hasStatus(404);
	}

	@Test
	void deleteReturns204() {
		var result = mvc.delete().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", "4").exchange();

		assertThat(result).hasStatus(204);
		verify(deleteAssignment).delete(assignment.id(), 4L);
	}

	@Test
	void deleteWithoutIfMatchReturns428() {
		assertThat(mvc.delete().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).exchange()).hasStatus(428);
	}

	@Test
	void deleteWithStaleVersionReturns412() {
		doThrow(new OptimisticLockingFailureException("stale")).when(deleteAssignment).delete(assignment.id(), 0L);

		assertThat(mvc.delete().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", "0").exchange())
				.hasStatus(412);
	}

	@Test
	void deleteOfAMissingAssignmentReturns404() {
		doThrow(new AssignmentNotFoundException(assignment.id())).when(deleteAssignment).delete(assignment.id(), 0L);

		assertThat(mvc.delete().with(admin()).uri(ASSIGNMENT_URI, assignment.id()).header("If-Match", "0").exchange())
				.hasStatus(404);
	}

	@Test
	void requestWithoutTokenReturns401Problem() {
		var result = mvc.get().uri("/api/v1/assignments/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70").exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json")
				.hasHeader("WWW-Authenticate", "Bearer");
	}

	@Test
	void hoursReturnsContractedPlannedAndDifferenceWithTwoDecimals() throws Exception {
		given(getAssignmentHours.get(assignment.id()))
				.willReturn(new AssignmentHours(new BigDecimal("30.00"), new BigDecimal("25.50")));

		var result = mvc.get().with(admin()).uri("/api/v1/assignments/{id}/hours", assignment.id()).exchange();

		assertThat(result).hasStatus(200);
		assertThat(result.getResponse().getContentAsString())
				.contains("\"contractedHours\":30.00", "\"plannedHours\":25.50", "\"difference\":-4.50");
	}

	@Test
	void hoursOfAMissingAssignmentReturns404() {
		given(getAssignmentHours.get(assignment.id())).willThrow(new AssignmentNotFoundException(assignment.id()));

		assertThat(mvc.get().with(admin()).uri("/api/v1/assignments/{id}/hours", assignment.id()).exchange())
				.hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void hoursWithoutTokenReturns401() {
		assertThat(mvc.get().uri("/api/v1/assignments/{id}/hours", assignment.id()).exchange()).hasStatus(401)
				.hasContentType(PROBLEM_JSON);
		verifyNoInteractions(getAssignmentHours);
	}

}
