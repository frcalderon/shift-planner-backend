package com.frcalderon.shiftplanner;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

// Documents the behaviour when the identity provider cannot be reached: the app starts, public paths work
// and protected ones fail with a 500 that does not leak internals
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureRestTestClient
@TestPropertySource(properties = "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://127.0.0.1:1/realms/none")
class IdentityProviderUnreachableIT {

	@Autowired
	private RestTestClient client;

	@Test
	void protectedPathFailsWith500WithoutLeakingDetails() {
		client.get().uri("/api/v1/stores").headers(TestTokens.bearer(new TestTokens().admin()))
				.exchange()
				.expectStatus().isEqualTo(500)
				.expectBody(String.class)
				.value(body -> assertThat(body).doesNotContain("127.0.0.1").doesNotContain("Connection")
						.doesNotContain("Exception").doesNotContain("issuer"));
	}

	@Test
	void requestWithoutTokenIsStill401() {
		client.get().uri("/api/v1/stores").exchange().expectStatus().isUnauthorized();
	}

	@Test
	void healthStaysPublic() {
		client.get().uri("/actuator/health/liveness").exchange().expectStatus().isOk();
	}

}
