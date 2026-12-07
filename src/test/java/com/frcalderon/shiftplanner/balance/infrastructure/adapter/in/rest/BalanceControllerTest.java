package com.frcalderon.shiftplanner.balance.infrastructure.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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

import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase.Result;
import com.frcalderon.shiftplanner.balance.application.usecase.CreateBalanceAdjustmentUseCase;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;

@WebMvcTest(BalanceController.class)
@ActiveProfiles("test")
@Import(BalanceRestMapperImpl.class)
class BalanceControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private CreateBalanceAdjustmentUseCase createAdjustment;

	private final UUID employeeId = UUID.randomUUID();

	private MvcTestResult post(String json) {
		return mvc.post().uri("/api/v1/employees/{id}/balance/adjustments", employeeId)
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
		var result = mvc.post().uri("/api/v1/employees/not-a-uuid/balance/adjustments")
				.contentType(MediaType.APPLICATION_JSON).content("{\"hours\":1,\"reason\":\"r\"}").exchange();

		assertThat(result).hasStatus(400);
	}

}
