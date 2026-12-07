package com.frcalderon.shiftplanner;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.util.Arrays;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// For @WebMvcTest slices (imported SecurityConfig, no decoder involved); ITs use TestTokens instead
public final class TestJwts {

	private TestJwts() {
	}

	public static RequestPostProcessor admin() {
		return user("admin", "ROLE_ADMIN");
	}

	public static RequestPostProcessor manager() {
		return user("manager", "ROLE_MANAGER");
	}

	public static RequestPostProcessor withoutKnownRoles() {
		return user("nobody");
	}

	private static RequestPostProcessor user(String username, String... authorities) {
		return jwt()
				.jwt(token -> token.subject(UUID.randomUUID().toString()).claim("preferred_username", username))
				.authorities(Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toArray(GrantedAuthority[]::new));
	}

}
