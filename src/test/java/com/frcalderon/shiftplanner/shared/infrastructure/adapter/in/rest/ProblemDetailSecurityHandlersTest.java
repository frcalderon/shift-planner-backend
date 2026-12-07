package com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ProblemDetailSecurityHandlersTest {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/stores");

	private final MockHttpServletResponse response = new MockHttpServletResponse();

	@Test
	void missingCredentialsGive401ProblemWithPlainBearerChallenge() throws Exception {
		new ProblemDetailAuthenticationEntryPoint(jsonMapper).commence(request, response,
				new InsufficientAuthenticationException("full authentication required"));

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getContentType()).isEqualTo("application/problem+json");
		assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
		JsonNode body = jsonMapper.readTree(response.getContentAsString());
		assertThat(body.get("status").asInt()).isEqualTo(401);
		assertThat(body.get("title").asString()).isEqualTo("Unauthorized");
		assertThat(body.get("detail").asString()).isEqualTo(ProblemDetailAuthenticationEntryPoint.DETAIL);
		assertThat(body.get("instance").asString()).isEqualTo("/api/v1/stores");
	}

	@Test
	void rejectedTokenGivesInvalidTokenChallengeWithoutTheReason() throws Exception {
		new ProblemDetailAuthenticationEntryPoint(jsonMapper).commence(request, response,
				new OAuth2AuthenticationException("Jwt expired at 2026-01-01"));

		assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer error=\"invalid_token\"");
		assertThat(response.getContentAsString()).doesNotContain("expired");
	}

	@Test
	void otherAuthenticationFailuresDoNotLeakTheirMessage() throws Exception {
		new ProblemDetailAuthenticationEntryPoint(jsonMapper).commence(request, response,
				new BadCredentialsException("internal reason"));

		assertThat(response.getContentAsString()).doesNotContain("internal reason");
	}

	@Test
	void accessDeniedGives403Problem() throws Exception {
		new ProblemDetailAccessDeniedHandler(jsonMapper).handle(request, response,
				new AccessDeniedException("internal reason"));

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentType()).isEqualTo("application/problem+json");
		JsonNode body = jsonMapper.readTree(response.getContentAsString());
		assertThat(body.get("status").asInt()).isEqualTo(403);
		assertThat(body.get("title").asString()).isEqualTo("Forbidden");
		assertThat(body.get("detail").asString()).isEqualTo(ProblemDetailAccessDeniedHandler.DETAIL);

		assertThat(response.getContentAsString()).doesNotContain("internal reason");
	}

	@Test
	void unparsableRequestUriIsNotEchoed() throws Exception {
		request.setRequestURI("/api/v1/a b|c");

		new ProblemDetailAccessDeniedHandler(jsonMapper).handle(request, response, new AccessDeniedException("x"));

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(jsonMapper.readTree(response.getContentAsString()).path("instance").isString()).isFalse();
	}

}
