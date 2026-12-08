package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.keycloak;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.keycloak.admin")
public record KeycloakAdminProperties(String baseUrl, String realm, String clientRegistrationId,
		Duration connectTimeout, Duration readTimeout, Integer pageSize) {

	public KeycloakAdminProperties {
		baseUrl = baseUrl == null ? "http://localhost:8180" : baseUrl;
		realm = realm == null ? "shift-planner" : realm;
		clientRegistrationId = clientRegistrationId == null ? "keycloak-admin" : clientRegistrationId;
		connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
		readTimeout = readTimeout == null ? Duration.ofSeconds(5) : readTimeout;
		pageSize = pageSize == null ? 100 : pageSize;
	}

}
