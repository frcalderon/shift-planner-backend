package com.frcalderon.shiftplanner.store.infrastructure.adapter.in.rest;

import java.util.List;
import java.util.Map;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.frcalderon.shiftplanner.store.domain.exception.InvalidStoreException;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@RestControllerAdvice(assignableTypes = StoreController.class)
class StoreExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(StoreNotFoundException.class)
	ProblemDetail handleStoreNotFound(StoreNotFoundException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ProblemDetail handleOptimisticLockingFailure(OptimisticLockingFailureException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_FAILED,
				"The supplied version does not match the current version of the store");
	}

	@ExceptionHandler(InvalidStoreException.class)
	ProblemDetail handleInvalidStore(InvalidStoreException ex) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request content.");
		body.setProperty("errors", List.of(fieldError(ex.field(), ex.code(), ex.getMessage())));
		return body;
	}

	@Override
	protected ResponseEntity<Object> handleServletRequestBindingException(ServletRequestBindingException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		if (ex instanceof MissingRequestHeaderException missing && HttpHeaders.IF_MATCH.equalsIgnoreCase(missing.getHeaderName())) {
			ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_REQUIRED,
					"The If-Match header is required; send the version of the store you last read.");
			return handleExceptionInternal(ex, body, headers, HttpStatus.PRECONDITION_REQUIRED, request);
		}
		return super.handleServletRequestBindingException(ex, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<Map<String, String>> errors = ex.getBindingResult().getAllErrors().stream()
				.map(error -> fieldError(error instanceof FieldError fe ? fe.getField() : error.getObjectName(),
						code(error), error.getDefaultMessage()))
				.toList();
		return validationResponse(ex, ex.getBody(), errors, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<Map<String, String>> errors = ex.getParameterValidationResults().stream()
				.flatMap(result -> result.getResolvableErrors().stream()
						.map(error -> fieldError(result.getMethodParameter().getParameterName(),
								code(error), error.getDefaultMessage())))
				.toList();
		return validationResponse(ex, ex.getBody(), errors, headers, status, request);
	}

	private ResponseEntity<Object> validationResponse(Exception ex, ProblemDetail body, List<Map<String, String>> errors,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		body.setProperty("errors", errors);
		return handleExceptionInternal(ex, body, headers, status, request);
	}

	private static String code(MessageSourceResolvable error) {
		String[] codes = error.getCodes();
		return codes == null || codes.length == 0 ? "Invalid" : codes[codes.length - 1];
	}

	private static Map<String, String> fieldError(String field, String code, String message) {
		return Map.of("field", String.valueOf(field), "code", String.valueOf(code), "message", String.valueOf(message));
	}

}
