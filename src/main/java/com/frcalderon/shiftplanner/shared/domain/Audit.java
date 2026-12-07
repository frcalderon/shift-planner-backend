package com.frcalderon.shiftplanner.shared.domain;

import java.time.Instant;

public record Audit(Instant createdAt, String createdBy, Instant updatedAt, String updatedBy, Long version) {
}
