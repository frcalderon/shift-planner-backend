package com.frcalderon.shiftplanner.planning.infrastructure.adapter.in.rest;

import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;

import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.ApiExceptionHandler;

@Order(ApiExceptionHandler.CONTEXT_ORDER)
@RestControllerAdvice(assignableTypes = { AssignmentController.class, ShiftController.class })
class PlanningExceptionHandler extends ApiExceptionHandler {

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ProblemDetail handleOptimisticLockingFailure(OptimisticLockingFailureException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_FAILED,
				"The supplied version does not match the current version of the resource");
	}

	@Override
	protected ResponseEntity<Object> handleServletRequestBindingException(ServletRequestBindingException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		if (ex instanceof MissingRequestHeaderException missing && HttpHeaders.IF_MATCH.equalsIgnoreCase(missing.getHeaderName())) {
			ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_REQUIRED,
					"The If-Match header is required; send the version of the resource you last read.");
			return handleExceptionInternal(ex, body, headers, HttpStatus.PRECONDITION_REQUIRED, request);
		}
		return super.handleServletRequestBindingException(ex, headers, status, request);
	}

}
