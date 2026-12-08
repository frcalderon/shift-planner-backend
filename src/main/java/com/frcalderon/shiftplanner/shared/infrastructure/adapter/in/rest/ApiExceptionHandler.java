package com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest;

import java.util.List;
import java.util.Map;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.frcalderon.shiftplanner.shared.domain.exception.AccessDeniedDomainException;
import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;
import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;
import com.frcalderon.shiftplanner.shared.domain.exception.ExternalServiceUnavailableException;
import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public abstract class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	public static final int CONTEXT_ORDER = 0;

	@ExceptionHandler(ResourceNotFoundException.class)
	protected ProblemDetail handleResourceNotFound(ResourceNotFoundException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(AccessDeniedDomainException.class)
	protected ProblemDetail handleAccessDenied(AccessDeniedDomainException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
	}

	@ExceptionHandler(ExternalServiceUnavailableException.class)
	protected ProblemDetail handleExternalServiceUnavailable(ExternalServiceUnavailableException ex) {
		log.warn("{}", ex.getMessage(), ex.getCause());
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
				"The identity provider is temporarily unavailable.");
	}

	@ExceptionHandler(BusinessRuleViolationException.class)
	protected ProblemDetail handleBusinessRuleViolation(BusinessRuleViolationException ex) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
		body.setProperty("code", ex.code());
		ex.properties().forEach(body::setProperty);
		return body;
	}

	@ExceptionHandler(DomainValidationException.class)
	protected ProblemDetail handleDomainValidation(DomainValidationException ex) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request content.");
		body.setProperty("errors", List.of(fieldError(ex.field(), ex.code(), ex.getMessage())));
		return body;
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
						.map(error -> fieldError(fieldName(result, error), code(error), error.getDefaultMessage())))
				.toList();
		return validationResponse(ex, ex.getBody(), errors, headers, status, request);
	}

	private static String fieldName(ParameterValidationResult result, MessageSourceResolvable error) {
		if (result instanceof ParameterErrors && error instanceof ObjectError objectError) {
			return objectError instanceof FieldError fe ? fe.getField() : objectError.getObjectName();
		}
		MethodParameter parameter = result.getMethodParameter();
		RequestHeader header = parameter.getParameterAnnotation(RequestHeader.class);
		if (header != null && !header.name().isEmpty()) {
			return header.name();
		}
		RequestParam param = parameter.getParameterAnnotation(RequestParam.class);
		if (param != null && !param.name().isEmpty()) {
			return param.name();
		}
		PathVariable path = parameter.getParameterAnnotation(PathVariable.class);
		if (path != null && !path.name().isEmpty()) {
			return path.name();
		}
		return parameter.getParameterName();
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
