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
	void swaggerUiIsNotPublic() {
		client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isUnauthorized();
		client.get().uri("/swagger-ui.html").exchange().expectStatus().isUnauthorized();
	}

	@Test
	void swaggerUiIsNotReachableEvenWithAToken() {
		client.get().uri("/swagger-ui/index.html").headers(tokens.asAdmin()).exchange().expectStatus().isNotFound();
		client.get().uri("/swagger-ui.html").headers(tokens.asAdmin()).exchange().expectStatus().isNotFound();
	}

	@Autowired
	private TestTokens tokens;

	@Test
	void specRequiresAuthentication() {
		client.get().uri("/openapi/v1/shift-planner-api.yaml").exchange().expectStatus().isUnauthorized();
	}

	@Test
	void specIsServedToAuthenticatedUsers() {
		client.get().uri("/openapi/v1/shift-planner-api.yaml")
				.headers(tokens.asAdmin())
				.exchange()
				.expectStatus().isOk()
				.expectBody(String.class)
				.value(body -> assertThat(body).contains("operationId: listStores"));
	}

}
