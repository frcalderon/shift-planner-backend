package com.frcalderon.shiftplanner.shared.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakJwtAuthenticationConverterTest {

	private final KeycloakJwtAuthenticationConverter converter = new KeycloakJwtAuthenticationConverter();

	@Test
	void mapsKnownRealmRolesToRoleAuthorities() {
		var authentication = converter.convert(jwt(claims -> claims.put("realm_access",
				Map.of("roles", List.of("ADMIN", "MANAGER")))));

		assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
				.containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_MANAGER");
	}

	@Test
	void ignoresRolesOutsideTheKnownSet() {
		var authentication = converter.convert(jwt(claims -> claims.put("realm_access",
				Map.of("roles", List.of("default-roles-shift-planner", "offline_access", "uma_authorization",
						"admin", "ROLE_ADMIN", "MANAGER", "MANAGER")))));

		assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
				.containsExactly("ROLE_MANAGER");
	}

	@Test
	void ignoresResourceRolesAndScopes() {
		var authentication = converter.convert(jwt(claims -> {
			claims.put("resource_access", Map.of("shift-planner-web", Map.of("roles", List.of("ADMIN"))));
			claims.put("roles", List.of("ADMIN"));
			claims.put("scope", "ADMIN");
		}));

		assertThat(authentication.getAuthorities()).isEmpty();
	}

	@Test
	void missingOrMalformedRealmAccessGivesNoAuthorities() {
		assertThat(converter.convert(jwt(claims -> { })).getAuthorities()).isEmpty();
		assertThat(converter.convert(jwt(claims -> claims.put("realm_access", "ADMIN"))).getAuthorities()).isEmpty();
		assertThat(converter.convert(jwt(claims -> claims.put("realm_access", Map.of("roles", "ADMIN"))))
				.getAuthorities()).isEmpty();
		assertThat(converter.convert(jwt(claims -> claims.put("realm_access", Map.of("roles", List.of(1, "ADMIN")))))
				.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
	}

	@Test
	void principalNameIsThePreferredUsername() {
		var authentication = converter.convert(jwt(claims -> claims.put("preferred_username", "ana")));

		assertThat(authentication.getName()).isEqualTo("ana");
	}

	@Test
	void principalNameFallsBackToTheSubject() {
		assertThat(converter.convert(jwt(claims -> { })).getName()).isEqualTo("user-id");
		assertThat(converter.convert(jwt(claims -> claims.put("preferred_username", " "))).getName())
				.isEqualTo("user-id");
	}

	private static Jwt jwt(Consumer<Map<String, Object>> customizer) {
		var claims = new java.util.HashMap<String, Object>();
		claims.put("sub", "user-id");
		customizer.accept(claims);
		return new Jwt("token", Instant.now(), Instant.now().plusSeconds(60), Map.of("alg", "RS256"), claims);
	}

}
