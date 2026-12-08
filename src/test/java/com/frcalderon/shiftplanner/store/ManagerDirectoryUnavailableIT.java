package com.frcalderon.shiftplanner.store;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;

// Keycloak is only needed by the manager endpoints that ask the directory; the rest of the API keeps working
@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@TestPropertySource(properties = { "app.keycloak.admin.base-url=http://127.0.0.1:1",
		"KEYCLOAK_TOKEN_URI=http://127.0.0.1:1/realms/none/protocol/openid-connect/token" })
class ManagerDirectoryUnavailableIT {

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Test
	void listingManagersAnswers503WithoutLeakingDetails() {
		client.get().uri("/api/v1/managers").headers(tokens.asAdmin()).exchange()
				.expectStatus().isEqualTo(503)
				.expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
				.expectBody()
				.jsonPath("$.status").isEqualTo(503)
				.jsonPath("$.detail").isEqualTo("The identity provider is temporarily unavailable.")
				.jsonPath("$.detail").value(detail -> assertThat((String) detail).doesNotContain("127.0.0.1"));
	}

	@Test
	void assigningStoresAnswers503() {
		client.put().uri("/api/v1/managers/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70/stores").headers(tokens.asAdmin())
				.contentType(MediaType.APPLICATION_JSON).body("{\"storeIds\":[]}").exchange()
				.expectStatus().isEqualTo(503)
				.expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void everythingElseKeepsWorking() {
		client.get().uri("/api/v1/stores").headers(tokens.asAdmin()).exchange().expectStatus().isOk();
		client.get().uri("/api/v1/managers/some-manager/stores").headers(tokens.asAdmin()).exchange()
				.expectStatus().isOk();
		client.get().uri("/actuator/health/liveness").exchange().expectStatus().isOk();
	}

	@Test
	void theManagerEndpointsStillRequireAdmin() {
		client.get().uri("/api/v1/managers").headers(tokens.asManager()).exchange().expectStatus().isForbidden();
	}

}
