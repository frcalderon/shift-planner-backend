package com.frcalderon.shiftplanner;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@TestPropertySource(properties = "springdoc.swagger-ui.enabled=false")
class ApiDocumentationDisabledIT {

	@Autowired
	private RestTestClient client;

	@Test
	void swaggerUiIsNotReachable() {
		client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isNotFound();
		client.get().uri("/swagger-ui.html").exchange().expectStatus().isNotFound();
	}

	@Test
	void specIsStillServed() {
		client.get().uri("/openapi/v1/shift-planner-api.yaml")
				.exchange()
				.expectStatus().isOk()
				.expectBody(String.class)
				.value(body -> assertThat(body).contains("operationId: listStores"));
	}

}
