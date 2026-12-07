package com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

public class ProblemDetailAuthenticationEntryPoint implements AuthenticationEntryPoint {

	static final String DETAIL = "Authentication is required to access this resource.";

	private final JsonMapper jsonMapper;

	public ProblemDetailAuthenticationEntryPoint(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		// the stock BearerTokenAuthenticationEntryPoint also advertises a resource_metadata URL built from the Host header
		// and the reason the token was rejected; neither is wanted here
		response.setHeader(HttpHeaders.WWW_AUTHENTICATE,
				authException instanceof OAuth2AuthenticationException ? "Bearer error=\"invalid_token\"" : "Bearer");
		ProblemResponseWriter.write(jsonMapper, request, response, HttpStatus.UNAUTHORIZED, DETAIL);
	}

}
