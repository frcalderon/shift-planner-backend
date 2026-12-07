package com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

public class ProblemDetailAccessDeniedHandler implements AccessDeniedHandler {

	static final String DETAIL = "You do not have permission to access this resource.";

	private final JsonMapper jsonMapper;

	public ProblemDetailAccessDeniedHandler(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response,
			AccessDeniedException accessDeniedException) throws IOException {
		ProblemResponseWriter.write(jsonMapper, request, response, HttpStatus.FORBIDDEN, DETAIL);
	}

}
