package com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class ErrorHandlingIT {

	private static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

	@Autowired
	private RestTestClient client;

	@Test
	void unknownRouteReturns404Problem() {
		client.get().uri("/api/v1/does-not-exist").exchange()
				.expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON)
				.expectBody().jsonPath("$.status").isEqualTo(404);
	}

	@Test
	void unsupportedMethodReturns405Problem() {
		client.patch().uri("/api/v1/stores").exchange()
				.expectStatus().isEqualTo(405)
				.expectHeader().exists("Allow")
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
	}

	@Test
	void unsupportedMediaTypeReturns415Problem() {
		client.post().uri("/api/v1/stores").contentType(MediaType.TEXT_PLAIN).body("x").exchange()
				.expectStatus().isEqualTo(415)
				.expectHeader().contentTypeCompatibleWith(PROBLEM_JSON);
	}

	@Test
	void actuatorHealthIsUnaffected() {
		client.get().uri("/actuator/health").exchange().expectStatus().isOk();
	}

}
