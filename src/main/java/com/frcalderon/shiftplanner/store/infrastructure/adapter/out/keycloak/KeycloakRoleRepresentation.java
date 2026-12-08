package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.keycloak;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
record KeycloakRoleRepresentation(String name) {
}
