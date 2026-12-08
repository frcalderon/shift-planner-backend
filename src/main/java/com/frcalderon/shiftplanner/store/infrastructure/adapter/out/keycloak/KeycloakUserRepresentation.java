package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.keycloak;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
record KeycloakUserRepresentation(String id, String username, String firstName, String lastName, String email) {
}
