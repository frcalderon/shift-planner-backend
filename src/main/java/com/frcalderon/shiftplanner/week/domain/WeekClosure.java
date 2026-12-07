package com.frcalderon.shiftplanner.week.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public record WeekClosure(UUID id, UUID storeId, IsoWeek week, Instant closedAt, String closedBy) {

	public WeekClosure {
		Objects.requireNonNull(storeId, "storeId");
		Objects.requireNonNull(week, "week");
	}

}
