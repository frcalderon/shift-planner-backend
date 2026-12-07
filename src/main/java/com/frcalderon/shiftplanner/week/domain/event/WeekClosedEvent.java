package com.frcalderon.shiftplanner.week.domain.event;

import java.util.List;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public record WeekClosedEvent(UUID closureId, UUID storeId, IsoWeek week, List<Entry> entries) {

	public WeekClosedEvent {
		entries = List.copyOf(entries);
	}

	// movementId is null when the assignment matched its contracted hours exactly
	public record Entry(UUID assignmentId, UUID employeeId, UUID movementId) {
	}

}
