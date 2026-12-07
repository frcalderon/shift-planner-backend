package com.frcalderon.shiftplanner.balance.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static com.frcalderon.shiftplanner.TestJwts.manager;
import static com.frcalderon.shiftplanner.TestJwts.withoutKnownRoles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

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
import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase.Result;
import com.frcalderon.shiftplanner.balance.application.usecase.CreateBalanceAdjustmentUseCase;
import com.frcalderon.shiftplanner.balance.application.usecase.ListBalanceMovementsUseCase;
import com.frcalderon.shiftplanner.shared.domain.PageResult;
import java.time.LocalDate;
import java.util.List;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;

@WebMvcTest(BalanceController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, BalanceRestMapperImpl.class })
class BalanceControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private CreateBalanceAdjustmentUseCase createAdjustment;

	@MockitoBean
	private ListBalanceMovementsUseCase listMovements;

	private final UUID employeeId = UUID.randomUUID();

	private MvcTestResult post(String json) {
		return mvc.post().with(admin()).uri("/api/v1/employees/{id}/balance/adjustments", employeeId)
				.contentType(MediaType.APPLICATION_JSON).content(json).exchange();
	}

	@Test
	void createReturns201WithMovementAndBalance() {
		UUID movementId = UUID.randomUUID();
		given(createAdjustment.create(any(), any(), any())).willReturn(new Result(
				new BalanceMovement(movementId, employeeId, new BigDecimal("-2.5"), BalanceMovementType.MANUAL_ADJUSTMENT,
						"Correction", null, null, null, Instant.parse("2026-10-22T09:15:30Z"), "system"),
				new BigDecimal("1.25")));

		var result = post("{\"hours\":-2.5,\"reason\":\"Correction\"}");

		assertThat(result).hasStatus(201).doesNotContainHeader("Location")
				.bodyText().contains("\"currentBalance\":1.25").contains("\"hours\":-2.50");
		assertThat(result).bodyJson().extractingPath("$.movement.id").isEqualTo(movementId.toString());
		assertThat(result).bodyJson().extractingPath("$.movement.employeeId").isEqualTo(employeeId.toString());
		assertThat(result).bodyJson().extractingPath("$.movement.type").isEqualTo("MANUAL_ADJUSTMENT");
		assertThat(result).bodyJson().extractingPath("$.movement.reason").isEqualTo("Correction");
		assertThat(result).bodyJson().extractingPath("$.movement.createdAt").isEqualTo("2026-10-22T09:15:30Z");
		verify(createAdjustment).create(employeeId, new BigDecimal("-2.5"), "Correction");
	}

	@Test
	void missingFieldsReturn400WithAnErrorPerField() {
		var result = post("{}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asList()
				.containsExactlyInAnyOrder("hours", "reason");
		verifyNoInteractions(createAdjustment);
	}

	@Test
	void tooLongReasonReturns400() {
		var result = post("{\"hours\":1,\"reason\":\"" + "a".repeat(501) + "\"}");

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("reason");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Size");
	}

	@Test
	void domainValidationReturns400WithFieldAndCode() {
		given(createAdjustment.create(any(), any(), any()))
				.willThrow(new InvalidBalanceMovementException("hoursAmount", "NotZero", "hoursAmount must not be zero"));

		var result = post("{\"hours\":0,\"reason\":\"Correction\"}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("hours");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("NotZero");
	}

	@Test
	void unknownEmployeeReturns404() {
		given(createAdjustment.create(any(), any(), any())).willThrow(new EmployeeNotFoundException(employeeId));

		var result = post("{\"hours\":1,\"reason\":\"Correction\"}");

		assertThat(result).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void malformedEmployeeIdReturns400() {
		var result = mvc.post().with(admin()).uri("/api/v1/employees/not-a-uuid/balance/adjustments")
				.contentType(MediaType.APPLICATION_JSON).content("{\"hours\":1,\"reason\":\"r\"}").exchange();

		assertThat(result).hasStatus(400);
	}

	private MvcTestResult get(String query) {
		return mvc.get().with(admin()).uri("/api/v1/employees/{id}/balance/movements" + query, employeeId).exchange();
	}

	@Test
	void listReturnsPageWithMetadata() {
		BalanceMovement movement = new BalanceMovement(UUID.randomUUID(), employeeId, new BigDecimal("4"),
				BalanceMovementType.WEEK_CLOSURE, "Week 42", 2026, 42, UUID.randomUUID(),
				Instant.parse("2026-10-22T09:15:30Z"), "system");
		given(listMovements.list(employeeId, BalanceMovementType.WEEK_CLOSURE, LocalDate.parse("2026-10-01"),
				LocalDate.parse("2026-10-31"), 1, 5)).willReturn(new PageResult<>(List.of(movement), 1, 5, 11));

		var result = get("?type=WEEK_CLOSURE&from=2026-10-01&to=2026-10-31&page=1&size=5");

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.page.totalPages").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.page.totalElements").isEqualTo(11);
		assertThat(result).bodyJson().extractingPath("$.page.number").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.content[0].type").isEqualTo("WEEK_CLOSURE");
		assertThat(result).bodyJson().extractingPath("$.content[0].weekNumber").isEqualTo(42);
		assertThat(result).bodyText().contains("\"hours\":4.00");
	}

	@Test
	void listUsesDefaultPagingAndNoFilters() {
		given(listMovements.list(employeeId, null, null, null, 0, 20)).willReturn(new PageResult<>(List.of(), 0, 20, 0));

		assertThat(get("")).hasStatus(200).bodyJson().extractingPath("$.page.totalPages").isEqualTo(0);
	}

	@Test
	void invalidTypeReturns400() {
		var result = get("?type=NOPE");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("type");
		verifyNoInteractions(listMovements);
	}

	@Test
	void invalidDateAndPagingReturn400() {
		assertThat(get("?from=2026-13-01")).hasStatus(400);
		assertThat(get("?to=yesterday")).hasStatus(400);
		assertThat(get("?size=101")).hasStatus(400);
		assertThat(get("?page=-1")).hasStatus(400);
		verifyNoInteractions(listMovements);
	}

	@Test
	void fromAfterToReturns400() {
		given(listMovements.list(any(), any(), any(), any(), anyInt(),
				anyInt()))
				.willThrow(new InvalidBalanceMovementException("from", "InvalidRange", "from must not be after to"));

		var result = get("?from=2026-10-02&to=2026-10-01");

		assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[0].field").isEqualTo("from");
	}

	@Test
	void listOfUnknownEmployeeReturns404() {
		given(listMovements.list(any(), any(), any(), any(), anyInt(),
				anyInt())).willThrow(new EmployeeNotFoundException(employeeId));

		assertThat(get("")).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void requestWithoutTokenReturns401Problem() {
		var result = mvc.get().uri("/api/v1/employees/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70/balance/movements").exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json")
				.hasHeader("WWW-Authenticate", "Bearer");
	}

	@Test
	void managerCannotCreateAdjustments() {
		var result = mvc.post().with(manager()).uri("/api/v1/employees/{id}/balance/adjustments", employeeId).contentType(MediaType.APPLICATION_JSON).content("{\"hours\":3.5,\"reason\":\"Extra\"}").exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(createAdjustment);
	}

	@Test
	void userWithoutKnownRolesCannotReadMovements() {
		var result = mvc.get().with(withoutKnownRoles()).uri("/api/v1/employees/{id}/balance/movements", employeeId).exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(listMovements);
	}

	@Test
	void managerPassesTheRoleCheckOnTheMovementsHistory() {
		var status = mvc.get().with(manager()).uri("/api/v1/employees/{id}/balance/movements", employeeId).exchange()
				.getResponse().getStatus();

		assertThat(status).isNotIn(401, 403);
	}

}
