package com.frcalderon.shiftplanner.week.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public record WeekPublication(UUID id, UUID storeId, IsoWeek week, Instant publishedAt, String publishedBy,
		List<PublishedEmployee> employees) {

	public WeekPublication {
		Objects.requireNonNull(storeId, "storeId");
		Objects.requireNonNull(week, "week");
		employees = List.copyOf(employees);
	}

}
