package com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Order(Ordered.LOWEST_PRECEDENCE)
@RestControllerAdvice
class GlobalExceptionHandler extends ApiExceptionHandler {

	@ExceptionHandler(AuthenticationException.class)
	ResponseEntity<ProblemDetail> handleAuthentication() {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
				.body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
						ProblemDetailAuthenticationEntryPoint.DETAIL));
	}

	@ExceptionHandler(AccessDeniedException.class)
	ProblemDetail handleAccessDenied() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ProblemDetailAccessDeniedHandler.DETAIL);
	}

	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception ex, WebRequest request) {
		if (request instanceof ServletWebRequest servletRequest) {
			log.error("Unhandled exception on {} {}", servletRequest.getHttpMethod(),
					servletRequest.getRequest().getRequestURI(), ex);
		}
		else {
			log.error("Unhandled exception", ex);
		}
		return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		if (statusCode.is5xxServerError()) {
			log.error("Server error {} while handling the request", statusCode.value(), ex);
		}
		return super.handleExceptionInternal(ex, body, headers, statusCode, request);
	}

}
