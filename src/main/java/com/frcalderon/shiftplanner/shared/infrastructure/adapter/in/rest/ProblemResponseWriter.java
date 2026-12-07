package com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

final class ProblemResponseWriter {

	private ProblemResponseWriter() {
	}

	static void write(JsonMapper jsonMapper, HttpServletRequest request, HttpServletResponse response,
			HttpStatus status, String detail) throws IOException {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
		try {
			body.setInstance(new URI(request.getRequestURI()));
		}
		catch (URISyntaxException ignored) {
			// an unparsable path is simply not echoed back
		}
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		jsonMapper.writeValue(response.getOutputStream(), body);
	}

}
