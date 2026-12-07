package com.frcalderon.shiftplanner;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class SecurityIT {

	private static final String STORES = "/api/v1/stores";

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Test
	void requestWithoutTokenIs401Problem() {
		assertUnauthorized(client.get().uri(STORES).exchange());
	}

	@Test
	void writeWithoutTokenIs401() {
		assertUnauthorized(client.post().uri(STORES).contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Nope\"}").exchange());
	}

	@Test
	void malformedTokenIs401() {
		assertUnauthorized(get("not-a-jwt"));
	}

	@Test
	void tokenSignedWithAnotherKeyIs401() {
		assertUnauthorized(get(tokens.signedWithOtherKey()));
	}

	@Test
	void expiredTokenIs401() {
		assertUnauthorized(get(tokens.expired()));
	}

	@Test
	void tokenFromAnotherIssuerIs401() {
		assertUnauthorized(get(tokens.wrongIssuer()));
	}

	@Test
	void tokenForAnotherAudienceIs401() {
		assertUnauthorized(get(tokens.wrongAudience()));
	}

	@Test
	void tokenNotYetValidIs401() {
		assertUnauthorized(get(tokens.notYetValid()));
	}

	@Test
	void hmacTokenSignedWithThePublicKeyIs401() {
		assertUnauthorized(get(tokens.hmacSignedWithPublicKey()));
	}

	@Test
	void unsignedTokenIs401() {
		var header = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes());
		var payload = java.util.Base64.getUrlEncoder().withoutPadding()
				.encodeToString(("{\"iss\":\"" + TestTokens.ISSUER + "\",\"aud\":\"" + TestTokens.AUDIENCE
						+ "\",\"sub\":\"x\"}").getBytes());
		assertUnauthorized(get(header + "." + payload + "."));
	}

	@Test
	void basicAuthIsNotAccepted() {
		assertUnauthorized(client.get().uri(STORES).headers(h -> h.setBasicAuth("admin", "admin")).exchange());
	}

	@Test
	void validAdminTokenIsAccepted() {
		get(tokens.admin()).expectStatus().isOk();
	}

	@Test
	void validManagerTokenIsAccepted() {
		get(tokens.manager(UUID.randomUUID().toString())).expectStatus().isOk();
	}

	@Test
	void tokenWithoutKnownRolesIsAuthenticatedButForbidden() {
		get(tokens.withoutKnownRoles()).expectStatus().isForbidden()
				.expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void unknownRouteIs404WithTokenAnd401Without() {
		client.get().uri("/api/v1/does-not-exist").headers(tokens.asAdmin()).exchange().expectStatus().isNotFound();
		assertUnauthorized(client.get().uri("/api/v1/does-not-exist").exchange());
	}

	@Test
	void healthIsPublic() {
		client.get().uri("/actuator/health").exchange().expectStatus().isOk();
		client.get().uri("/actuator/health/liveness").exchange().expectStatus().isOk();
		client.get().uri("/actuator/health/readiness").exchange().expectStatus().isOk();
	}

	@Test
	void otherActuatorPathsRequireAuthentication() {
		assertUnauthorized(client.get().uri("/actuator/info").exchange());
	}

	@Test
	void apiDocumentationIsPublicWhileSwaggerUiIsEnabled() {
		client.get().uri("/openapi/v1/shift-planner-api.yaml").exchange().expectStatus().isOk();
		client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isOk();
	}

	@Test
	void sessionIsNeverCreated() {
		get(tokens.admin()).expectHeader().doesNotExist("Set-Cookie");
	}

	@Test
	void unauthorizedBodyHidesTheReason() {
		var body = get(tokens.expired()).expectBody(String.class).returnResult().getResponseBody();
		assertThat(body).doesNotContain("expired").doesNotContain("Jwt");
	}

	@Test
	void unauthorizedResponseDeclaresTheBearerChallenge() {
		client.get().uri(STORES).exchange().expectStatus().isUnauthorized()
				.expectHeader().value("WWW-Authenticate", value -> assertThat(value).startsWith("Bearer"));
		get(tokens.expired()).expectStatus().isUnauthorized()
				.expectHeader().value("WWW-Authenticate", value -> assertThat(value).startsWith("Bearer"));
	}

	private RestTestClient.ResponseSpec get(String token) {
		return client.get().uri(STORES).headers(TestTokens.bearer(token)).exchange();
	}

	private static void assertUnauthorized(RestTestClient.ResponseSpec response) {
		response.expectStatus().isUnauthorized()
				.expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
				.expectHeader().value("WWW-Authenticate", value -> assertThat(value).startsWith("Bearer"))
				.expectBody()
				.jsonPath("$.status").isEqualTo(401)
				.jsonPath("$.title").isEqualTo("Unauthorized")
				.jsonPath("$.detail").isEqualTo("Authentication is required to access this resource.");
	}

}
