package com.frcalderon.shiftplanner.shared.infrastructure.security;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.shared.domain.security.CurrentUser;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUserProvider;
import com.frcalderon.shiftplanner.shared.domain.security.Role;

@Component
class SecurityContextCurrentUserProvider implements CurrentUserProvider {

	@Override
	public Optional<CurrentUser> current() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken) {
			return Optional.empty();
		}
		String id = authentication instanceof JwtAuthenticationToken jwt ? jwt.getToken().getSubject()
				: authentication.getName();
		return Optional.of(new CurrentUser(id, authentication.getName(), roles(authentication)));
	}

	private static Set<Role> roles(Authentication authentication) {
		Set<Role> roles = EnumSet.noneOf(Role.class);
		for (GrantedAuthority authority : authentication.getAuthorities()) {
			for (Role role : Role.values()) {
				if (authority.getAuthority().equals(KeycloakRealmRoleConverter.AUTHORITY_PREFIX + role.name())) {
					roles.add(role);
				}
			}
		}
		return roles;
	}

}
