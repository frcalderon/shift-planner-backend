package com.frcalderon.shiftplanner.shared.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import com.frcalderon.shiftplanner.shared.domain.security.Role;

class SecurityContextCurrentUserProviderTest {

	private final SecurityContextCurrentUserProvider provider = new SecurityContextCurrentUserProvider();

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void noAuthenticationMeansNoUser() {
		assertThat(provider.current()).isEmpty();
	}

	@Test
	void anonymousIsNotAUser() {
		SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("key", "anonymousUser",
				AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

		assertThat(provider.current()).isEmpty();
	}

	@Test
	void jwtAuthenticationGivesSubjectUsernameAndKnownRoles() {
		var jwt = new Jwt("token", Instant.now(), Instant.now().plusSeconds(60), Map.of("alg", "RS256"),
				Map.of("sub", "0198f2c4", "preferred_username", "ana", "realm_access",
						Map.of("roles", List.of("MANAGER", "other"))));
		SecurityContextHolder.getContext().setAuthentication(new KeycloakJwtAuthenticationConverter().convert(jwt));

		var user = provider.current().orElseThrow();

		assertThat(user.id()).isEqualTo("0198f2c4");
		assertThat(user.username()).isEqualTo("ana");
		assertThat(user.roles()).containsExactly(Role.MANAGER);
		assertThat(user.hasRole(Role.ADMIN)).isFalse();
	}

	@Test
	void otherAuthenticationsUseTheirNameAndIgnoreUnknownAuthorities() {
		SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("bob",
				"n/a", AuthorityUtils.createAuthorityList("ROLE_ADMIN", "ROLE_OTHER", "ADMIN")));

		var user = provider.current().orElseThrow();

		assertThat(user.id()).isEqualTo("bob");
		assertThat(user.username()).isEqualTo("bob");
		assertThat(user.roles()).containsExactly(Role.ADMIN);
	}

}
