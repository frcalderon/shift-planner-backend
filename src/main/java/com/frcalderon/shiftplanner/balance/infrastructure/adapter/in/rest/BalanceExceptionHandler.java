package com.frcalderon.shiftplanner.balance.infrastructure.adapter.in.rest;

import java.util.List;
import java.util.Map;

import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.ApiExceptionHandler;

@Order(ApiExceptionHandler.CONTEXT_ORDER)
@RestControllerAdvice(assignableTypes = BalanceController.class)
class BalanceExceptionHandler extends ApiExceptionHandler {

	// The domain names the amount hoursAmount; the request field is hours
	@ExceptionHandler(InvalidBalanceMovementException.class)
	ProblemDetail handleInvalidBalanceMovement(InvalidBalanceMovementException ex) {
		String field = "hoursAmount".equals(ex.field()) ? "hours" : ex.field();
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request content.");
		body.setProperty("errors", List.of(Map.of("field", field, "code", ex.code(), "message", ex.getMessage())));
		return body;
	}

}
