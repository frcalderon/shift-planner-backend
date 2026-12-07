package com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.context.request.ServletWebRequest;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;
import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;
import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

class GlobalExceptionHandlerTest {

	private static final String PROBLEM_JSON = "application/problem+json";

	private MockMvcTester mvc;

	@BeforeEach
	void setUp() {
		mvc = MockMvcTester.create(MockMvcBuilders.standaloneSetup(new FixtureController())
				.setControllerAdvice(new GlobalExceptionHandler()).build());
	}

	@Test
	void unexpectedExceptionReturns500WithoutLeakingInternals() {
		var result = mvc.get().uri("/boom").exchange();

		assertThat(result).hasStatus(500).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.detail").isEqualTo("An unexpected error occurred.");
		assertThat(result).bodyText().doesNotContain("secret").doesNotContain("IllegalStateException")
				.doesNotContain("stackTrace");
	}

	@Test
	void authenticationExceptionReturns401WithBearerChallenge() {
		var result = mvc.get().uri("/unauthenticated").exchange();

		assertThat(result).hasStatus(401).hasContentType(PROBLEM_JSON).hasHeader("WWW-Authenticate", "Bearer")
				.bodyText().doesNotContain("internal reason");
	}

	@Test
	void accessDeniedExceptionReturns403() {
		var result = mvc.get().uri("/denied").exchange();

		assertThat(result).hasStatus(403).hasContentType(PROBLEM_JSON).bodyText().doesNotContain("internal reason");
	}

	@Test
	void authorizationDeniedExceptionReturns403() {
		var result = mvc.get().uri("/authorization-denied").exchange();

		assertThat(result).hasStatus(403).hasContentType(PROBLEM_JSON).bodyText().doesNotContain("internal reason");
	}

	@Test
	void businessRuleViolationReturns409WithCodeAndExtensionMembers() {
		var result = mvc.get().uri("/conflict").exchange();

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("SHIFT_OVERLAP");
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Shift overlaps");
		assertThat(result).bodyJson().extractingPath("$.conflictingShiftIds[0]").isEqualTo("s1");
	}

	@Test
	void resourceNotFoundReturns404WithMessageAsDetail() {
		var result = mvc.get().uri("/missing").exchange();

		assertThat(result).hasStatus(404).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.detail").isEqualTo("Thing not found");
	}

	@Test
	void domainValidationReturns400WithErrors() {
		var result = mvc.get().uri("/invalid").exchange();

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Invalid request content.");
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("name");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Blank");
		assertThat(result).bodyJson().extractingPath("$.errors[0].message").isEqualTo("name must not be blank");
	}

	@Test
	void beanValidationReturns400WithErrors() {
		var result = mvc.post().uri("/validated").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}")
				.exchange();

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("name");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("NotBlank");
	}

	@Test
	void malformedJsonReturns400() {
		var result = mvc.post().uri("/validated").contentType(MediaType.APPLICATION_JSON).content("{oops").exchange();

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
	}

	@Test
	void unsupportedMethodReturns405WithAllowHeader() {
		var result = mvc.post().uri("/boom").exchange();

		assertThat(result).hasStatus(405).hasContentType(PROBLEM_JSON).hasHeader("Allow", "GET");
	}

	@Test
	void unsupportedMediaTypeReturns415() {
		var result = mvc.post().uri("/validated").contentType(MediaType.TEXT_PLAIN).content("x").exchange();

		assertThat(result).hasStatus(415).hasContentType(PROBLEM_JSON);
	}

	@Test
	void notAcceptableReturns406() {
		var result = mvc.get().uri("/conflict").accept(MediaType.APPLICATION_XML).exchange();

		assertThat(result).hasStatus(406);
	}

	@Test
	void unknownRouteReturns404Problem() {
		var result = mvc.get().uri("/does-not-exist").exchange();

		assertThat(result).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void serverErrorsProducedByTheBaseHandlerAreLoggedWithTheirCause() {
		var logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
		var appender = new ListAppender<ILoggingEvent>();
		appender.start();
		logger.addAppender(appender);
		try {
			var cause = new IllegalStateException("not writable");
			var response = new GlobalExceptionHandler().handleExceptionInternal(cause,
					ProblemDetail.forStatus(500), new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR,
					new ServletWebRequest(new MockHttpServletRequest()));

			assertThat(response.getStatusCode().value()).isEqualTo(500);
			assertThat(appender.list).singleElement().satisfies(event -> {
				assertThat(event.getLevel()).isEqualTo(Level.ERROR);
				assertThat(event.getThrowableProxy().getMessage()).isEqualTo("not writable");
			});
		}
		finally {
			logger.detachAppender(appender);
		}
	}

	@Test
	void clientErrorsProducedByTheBaseHandlerAreNotLogged() {
		var logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
		var appender = new ListAppender<ILoggingEvent>();
		appender.start();
		logger.addAppender(appender);
		try {
			new GlobalExceptionHandler().handleExceptionInternal(new IllegalStateException("x"),
					ProblemDetail.forStatus(400), new HttpHeaders(), HttpStatus.BAD_REQUEST,
					new ServletWebRequest(new MockHttpServletRequest()));

			assertThat(appender.list).isEmpty();
		}
		finally {
			logger.detachAppender(appender);
		}
	}

	@Test
	void uuidExtensionPropertyIsSerializedAsString() {
		var result = mvc.get().uri("/conflict-uuid").exchange();

		assertThat(result).hasStatus(409).bodyJson().extractingPath("$.shiftId")
				.isEqualTo("0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70");
	}

	record Body(@NotBlank String name) {
	}

	static class ThingNotFound extends ResourceNotFoundException {

		ThingNotFound() {
			super("Thing not found");
		}

	}

	static class ShiftOverlap extends BusinessRuleViolationException {

		ShiftOverlap() {
			super("SHIFT_OVERLAP", "Shift overlaps", Map.of("conflictingShiftIds", List.of("s1")));
		}

	}

	static class UuidConflict extends BusinessRuleViolationException {

		UuidConflict() {
			super("UUID_RULE", "Conflict", Map.of("shiftId", UUID.fromString("0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70")));
		}

	}

	@RestController
	static class FixtureController {

		@GetMapping("/boom")
		String boom() {
			throw new IllegalStateException("secret");
		}

		@GetMapping(path = "/conflict", produces = MediaType.APPLICATION_JSON_VALUE)
		String conflict() {
			throw new ShiftOverlap();
		}

		@GetMapping(path = "/conflict-uuid", produces = MediaType.APPLICATION_JSON_VALUE)
		String conflictUuid() {
			throw new UuidConflict();
		}

		@GetMapping("/unauthenticated")
		String unauthenticated() {
			throw new BadCredentialsException("internal reason");
		}

		@GetMapping("/denied")
		String denied() {
			throw new AccessDeniedException("internal reason");
		}

		@GetMapping("/authorization-denied")
		String authorizationDenied() {
			throw new AuthorizationDeniedException("internal reason", new AuthorizationDecision(false));
		}

		@GetMapping("/missing")
		String missing() {
			throw new ThingNotFound();
		}

		@GetMapping("/invalid")
		String invalid() {
			throw new DomainValidationException("name", "Blank", "name must not be blank");
		}

		@PostMapping(path = "/validated", consumes = MediaType.APPLICATION_JSON_VALUE)
		String validated(@Valid @RequestBody Body body) {
			return body.name();
		}

	}

}
