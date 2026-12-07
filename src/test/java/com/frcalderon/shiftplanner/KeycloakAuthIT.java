package com.frcalderon.shiftplanner;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import tools.jackson.databind.json.JsonMapper;

// End to end: the application validates tokens issued by the real Keycloak with the versioned realm
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureRestTestClient
class KeycloakAuthIT {

	private static final KeycloakTestContainer KEYCLOAK = new KeycloakTestContainer();
	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@DynamicPropertySource
	static void keycloak(DynamicPropertyRegistry registry) {
		KEYCLOAK.start();
		registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", KEYCLOAK::issuer);
	}

	@AfterAll
	static void stop() {
		KEYCLOAK.stop();
	}

	@Test
	void adminTokenFromKeycloakIsAccepted() {
		client.get().uri("/api/v1/stores").headers(h -> h.setBearerAuth(token("admin")))
				.exchange().expectStatus().isOk();
	}

	@Test
	void managerTokenFromKeycloakIsAccepted() {
		client.get().uri("/api/v1/stores").headers(h -> h.setBearerAuth(token("manager")))
				.exchange().expectStatus().isOk();
	}

	@Test
	void auditFieldsHoldTheKeycloakUsername() {
		jdbc.execute("truncate table stores cascade");

		client.post().uri("/api/v1/stores").headers(h -> h.setBearerAuth(token("admin")))
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"E2E\"}")
				.exchange().expectStatus().isCreated()
				.expectBody()
				.jsonPath("$.createdBy").isEqualTo("admin")
				.jsonPath("$.updatedBy").isEqualTo("admin");
	}

	@Test
	void tokenSignedLocallyIsRejectedByTheKeycloakDecoder() {
		client.get().uri("/api/v1/stores").headers(TestTokens.bearer(new TestTokens().admin()))
				.exchange().expectStatus().isUnauthorized();
	}

	@Test
	void missingTokenIsRejected() {
		client.get().uri("/api/v1/stores").exchange().expectStatus().isUnauthorized();
	}

	private static String token(String username) {
		try {
			return requestToken(username);
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static String requestToken(String username) throws Exception {
		String form = "client_id=shift-planner-cli&grant_type=password&username=" + encode(username)
				+ "&password=" + encode(username);
		HttpResponse<String> response = HttpClient.newHttpClient().send(
				HttpRequest.newBuilder(URI.create(KEYCLOAK.issuer() + "/protocol/openid-connect/token"))
						.header("Content-Type", "application/x-www-form-urlencoded")
						.POST(HttpRequest.BodyPublishers.ofString(form)).build(),
				HttpResponse.BodyHandlers.ofString());
		return JSON.readTree(response.body()).get("access_token").asString();
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

}
