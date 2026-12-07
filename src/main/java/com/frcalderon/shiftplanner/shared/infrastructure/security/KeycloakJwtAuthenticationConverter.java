package com.frcalderon.shiftplanner.shared.infrastructure.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public class KeycloakJwtAuthenticationConverter implements Converter<Jwt, JwtAuthenticationToken> {

	private static final String USERNAME_CLAIM = "preferred_username";

	private final KeycloakRealmRoleConverter roles = new KeycloakRealmRoleConverter();

	@Override
	public JwtAuthenticationToken convert(Jwt jwt) {
		String username = jwt.getClaimAsString(USERNAME_CLAIM);
		String name = username == null || username.isBlank() ? jwt.getSubject() : username;
		return new JwtAuthenticationToken(jwt, roles.convert(jwt), name);
	}

}
