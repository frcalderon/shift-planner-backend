package com.frcalderon.shiftplanner.shared.domain.security;

import java.util.Set;

public record CurrentUser(String id, String username, Set<Role> roles) {

	public CurrentUser {
		roles = Set.copyOf(roles);
	}

	public boolean hasRole(Role role) {
		return roles.contains(role);
	}

}
