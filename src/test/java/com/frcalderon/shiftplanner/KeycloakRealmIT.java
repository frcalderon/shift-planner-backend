package com.frcalderon.shiftplanner;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KeycloakRealmIT {

	private static final KeycloakTestContainer KEYCLOAK = new KeycloakTestContainer();
	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final HttpClient HTTP = HttpClient.newHttpClient();

	@BeforeAll
	static void start() {
		KEYCLOAK.start();
	}

	@AfterAll
	static void stop() {
		KEYCLOAK.stop();
	}

	@ParameterizedTest
	@CsvSource({"admin,ADMIN", "manager,MANAGER"})
	void devUserGetsTokenWithIssuerAudienceAndRole(String username, String role) throws Exception {
		HttpResponse<String> response = tokenRequest(Map.of("client_id", "shift-planner-cli",
				"grant_type", "password", "username", username, "password", username));

		assertThat(response.statusCode()).isEqualTo(200);
		JsonNode claims = claims(JSON.readTree(response.body()).get("access_token").asString());
		assertThat(claims.get("iss").asString()).isEqualTo(KEYCLOAK.issuer());
		assertThat(strings(claims.get("aud"))).contains("shift-planner-api");
		assertThat(strings(claims.get("realm_access").get("roles"))).containsExactly(role);
		assertThat(claims.get("preferred_username").asString()).isEqualTo(username);
		assertThat(claims.get("sub").asString()).isNotBlank();
	}

	@Test
	void webClientDoesNotAllowDirectAccessGrant() throws Exception {
		HttpResponse<String> response = tokenRequest(Map.of("client_id", "shift-planner-web",
				"grant_type", "password", "username", "admin", "password", "admin"));

		assertThat(response.statusCode()).isEqualTo(400);
		assertThat(JSON.readTree(response.body()).get("error").asString()).isEqualTo("unauthorized_client");
	}

	@Test
	void webClientRequiresPkce() throws Exception {
		HttpResponse<String> response = get(KEYCLOAK.issuer() + "/protocol/openid-connect/auth"
				+ "?client_id=shift-planner-web&response_type=code&scope=openid"
				+ "&redirect_uri=" + encode("http://localhost:5173/callback"), null);

		assertThat(response.headers().firstValue("Location").orElse(response.body()))
				.contains("error=invalid_request")
				.contains("code_challenge_method");
	}

	@Test
	void backendServiceAccountReadsManagersButCannotWrite() throws Exception {
		HttpResponse<String> tokenResponse = tokenRequest(Map.of("client_id", "shift-planner-backend",
				"client_secret", "dev-backend-secret", "grant_type", "client_credentials"));
		assertThat(tokenResponse.statusCode()).isEqualTo(200);
		String token = JSON.readTree(tokenResponse.body()).get("access_token").asString();

		HttpResponse<String> managers = get(KEYCLOAK.adminApi() + "/roles/MANAGER/users?briefRepresentation=true", token);
		assertThat(managers.statusCode()).isEqualTo(200);
		assertThat(JSON.readTree(managers.body()).valueStream().map(user -> user.get("username").asString()))
				.containsExactly("manager");

		HttpResponse<String> create = send(HttpRequest.newBuilder(URI.create(KEYCLOAK.adminApi() + "/users"))
				.header("Authorization", "Bearer " + token)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"intruder\"}")));
		assertThat(create.statusCode()).isEqualTo(403);

		HttpResponse<String> clients = get(KEYCLOAK.adminApi() + "/clients", token);
		assertThat(clients.statusCode()).isEqualTo(403);
	}

	@Test
	void backendClientRejectsWrongSecret() throws Exception {
		HttpResponse<String> response = tokenRequest(Map.of("client_id", "shift-planner-backend",
				"client_secret", "wrong", "grant_type", "client_credentials"));

		assertThat(response.statusCode()).isEqualTo(401);
	}

	private static HttpResponse<String> tokenRequest(Map<String, String> form) throws Exception {
		String body = form.entrySet().stream()
				.map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
				.collect(Collectors.joining("&"));
		return send(HttpRequest.newBuilder(URI.create(KEYCLOAK.issuer() + "/protocol/openid-connect/token"))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(body)));
	}

	private static HttpResponse<String> get(String url, String bearer) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).GET();
		if (bearer != null) {
			request.header("Authorization", "Bearer " + bearer);
		}
		return send(request);
	}

	private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
		return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static JsonNode claims(String jwt) {
		byte[] payload = Base64.getUrlDecoder().decode(jwt.split("\\.")[1]);
		return JSON.readTree(new String(payload, StandardCharsets.UTF_8));
	}

	private static List<String> strings(JsonNode node) {
		return node.isArray() ? node.valueStream().map(JsonNode::asString).toList() : List.of(node.asString());
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

}
