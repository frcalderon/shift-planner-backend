package com.frcalderon.shiftplanner.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.KeycloakTestContainer;
import com.frcalderon.shiftplanner.TestTokens;
import com.frcalderon.shiftplanner.store.domain.Manager;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerDirectory;

// The adapter against the real Keycloak with the versioned realm: it proves the read-only service account is enough
@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class ManagerDirectoryKeycloakIT {

	private static final KeycloakTestContainer KEYCLOAK = new KeycloakTestContainer();

	@Autowired
	private ManagerDirectory directory;

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@DynamicPropertySource
	static void keycloak(DynamicPropertyRegistry registry) {
		KEYCLOAK.start();
		registry.add("app.keycloak.admin.base-url", () -> KEYCLOAK.baseUrl());
		registry.add("app.keycloak.admin.realm", () -> KeycloakTestContainer.REALM);
		registry.add("KEYCLOAK_TOKEN_URI", () -> KEYCLOAK.issuer() + "/protocol/openid-connect/token");
	}

	@AfterAll
	static void stop() {
		KEYCLOAK.stop();
	}

	@Test
	void listsTheManagerAndNotTheAdmin() {
		assertThat(directory.findAll()).extracting(Manager::username).containsExactly("manager");
	}

	@Test
	void findsAManagerByIdWithItsDetails() {
		var id = directory.findAll().getFirst().id();

		assertThat(directory.findById(id)).hasValueSatisfying(manager -> {
			assertThat(manager.username()).isEqualTo("manager");
			assertThat(manager.id()).isEqualTo(id);
		});
	}

	@Test
	void aUserWithoutTheManagerRoleIsNotAManager() {
		var adminId = realmUserId("admin");

		assertThat(directory.findById(new ManagerId(adminId))).isEmpty();
	}

	@Test
	void unknownIdsAreNotManagers() {
		assertThat(directory.findById(new ManagerId("00000000-0000-0000-0000-000000000000"))).isEmpty();
		assertThat(directory.findById(new ManagerId("not-even-a-uuid"))).isEmpty();
		assertThat(directory.findById(new ManagerId("../../users"))).isEmpty();
	}

	@Test
	void theApiListsTheRealManagers() {
		client.get().uri("/api/v1/managers").headers(tokens.asAdmin()).exchange().expectStatus().isOk().expectBody()
				.jsonPath("$.length()").isEqualTo(1)
				.jsonPath("$[0].username").isEqualTo("manager");
	}

	private String realmUserId(String username) {
		try {
			var token = adminToken();
			var request = java.net.http.HttpRequest
					.newBuilder(java.net.URI.create(KEYCLOAK.adminApi() + "/users?username=" + username + "&exact=true"))
					.header("Authorization", "Bearer " + token).build();
			var response = java.net.http.HttpClient.newHttpClient().send(request,
					java.net.http.HttpResponse.BodyHandlers.ofString());
			var matcher = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(response.body());
			assertThat(matcher.find()).isTrue();
			return matcher.group(1);
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static String adminToken() throws Exception {
		var request = java.net.http.HttpRequest
				.newBuilder(java.net.URI.create(KEYCLOAK.baseUrl() + "/realms/master/protocol/openid-connect/token"))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(java.net.http.HttpRequest.BodyPublishers
						.ofString("client_id=admin-cli&grant_type=password&username=admin&password=admin"))
				.build();
		var response = java.net.http.HttpClient.newHttpClient().send(request,
				java.net.http.HttpResponse.BodyHandlers.ofString());
		var matcher = Pattern.compile("\"access_token\":\"([^\"]+)\"").matcher(response.body());
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

}
