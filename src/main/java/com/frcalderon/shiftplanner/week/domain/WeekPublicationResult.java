package com.frcalderon.shiftplanner.week.domain;

import java.util.List;
import java.util.UUID;

public record WeekPublicationResult(WeekPublication publication, List<UUID> notifiedEmployeeIds) {

	public WeekPublicationResult {
		notifiedEmployeeIds = List.copyOf(notifiedEmployeeIds);
	}

}
