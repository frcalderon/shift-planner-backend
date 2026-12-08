package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.keycloak;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.security.oauth2.client.ClientAuthorizationException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.frcalderon.shiftplanner.shared.domain.security.Role;
import com.frcalderon.shiftplanner.store.domain.Manager;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.exception.ManagerDirectoryUnavailableException;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerDirectory;

public class KeycloakManagerDirectory implements ManagerDirectory {

	private static final String MANAGER_ROLE = Role.MANAGER.name();

	private final RestClient client;
	private final String realm;
	private final int pageSize;

	public KeycloakManagerDirectory(RestClient client, String realm, int pageSize) {
		this.client = client;
		this.realm = realm;
		this.pageSize = pageSize;
	}

	@Override
	public List<Manager> findAll() {
		return call(() -> {
			var managers = new ArrayList<Manager>();
			for (int first = 0;; first += pageSize) {
				int offset = first;
				List<KeycloakUserRepresentation> page = client.get()
						.uri("/admin/realms/{realm}/roles/{role}/users?briefRepresentation=true&first={first}&max={max}",
								realm, MANAGER_ROLE, offset, pageSize)
						.retrieve().body(new ParameterizedTypeReference<>() {
						});
				if (page == null || page.isEmpty()) {
					break;
				}
				page.forEach(user -> managers.add(toManager(user)));
				if (page.size() < pageSize) {
					break;
				}
			}
			managers.sort(Comparator.comparing(Manager::username));
			return managers;
		});
	}

	@Override
	public Optional<Manager> findById(ManagerId id) {
		if (!isUuid(id.value())) {
			return Optional.empty();
		}
		return call(() -> {
			var user = client.get().uri("/admin/realms/{realm}/users/{id}", realm, id.value())
					.exchange((request, response) -> {
						HttpStatusCode status = response.getStatusCode();
						if (status.value() == 404) {
							return Optional.<KeycloakUserRepresentation>empty();
						}
						if (status.isError()) {
							throw new ManagerDirectoryUnavailableException(
									new IllegalStateException("Keycloak answered " + status.value()));
						}
						return Optional.ofNullable(response.bodyTo(KeycloakUserRepresentation.class));
					});
			if (user.isEmpty()) {
				return Optional.<Manager>empty();
			}
			List<KeycloakRoleRepresentation> roles = client.get()
					.uri("/admin/realms/{realm}/users/{id}/role-mappings/realm/composite", realm, id.value())
					.retrieve().body(new ParameterizedTypeReference<>() {
					});
			boolean isManager = roles != null && roles.stream().anyMatch(role -> MANAGER_ROLE.equals(role.name()));
			return isManager ? Optional.of(toManager(user.get())) : Optional.<Manager>empty();
		});
	}

	private static boolean isUuid(String value) {
		try {
			return UUID.fromString(value).toString().equalsIgnoreCase(value);
		}
		catch (IllegalArgumentException e) {
			return false;
		}
	}

	private static Manager toManager(KeycloakUserRepresentation user) {
		return new Manager(new ManagerId(user.id()), user.username(), user.firstName(), user.lastName(), user.email());
	}

	private static <T> T call(java.util.function.Supplier<T> action) {
		try {
			return action.get();
		}
		catch (ManagerDirectoryUnavailableException e) {
			throw e;
		}
		catch (RestClientException | ClientAuthorizationException e) {
			throw new ManagerDirectoryUnavailableException(e);
		}
	}

}
