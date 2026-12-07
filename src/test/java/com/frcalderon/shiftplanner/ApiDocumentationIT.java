package com.frcalderon.shiftplanner;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.client.RestTestClient;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class ApiDocumentationIT {

	@Autowired
	private RestTestClient client;

	@Test
	void servesOwnOpenApiSpec() {
		client.get().uri("/openapi/v1/shift-planner-api.yaml")
				.exchange()
				.expectStatus().isOk()
				.expectBody(String.class)
				.value(body -> assertThat(body).contains("operationId: listStores"));
	}

	@Test
	void specDeclaresTheBearerScheme() {
		client.get().uri("/openapi/v1/shift-planner-api.yaml")
				.exchange()
				.expectStatus().isOk()
				.expectBody(String.class)
				.value(body -> assertThat(body).contains("bearerAuth:", "scheme: bearer"));
	}

	@Test
	void servesSwaggerUi() {
		client.get().uri("/swagger-ui/index.html")
				.exchange()
				.expectStatus().isOk();
	}

	@Test
	void swaggerUiHtmlRedirectsToUi() {
		client.get().uri("/swagger-ui.html")
				.exchange()
				.expectStatus().is3xxRedirection()
				.expectHeader().value("Location", l -> assertThat(l).contains("/swagger-ui/index.html"));
	}

	@Test
	void swaggerUiPointsToOwnSpec() {
		client.get().uri("/v3/api-docs/swagger-config")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.url").isEqualTo("/openapi/v1/shift-planner-api.yaml");
	}

	@Test
	void doesNotExposeCodeGeneratedSpec() {
		client.get().uri("/v3/api-docs")
				.exchange()
				.expectStatus().isNotFound();
	}

}
