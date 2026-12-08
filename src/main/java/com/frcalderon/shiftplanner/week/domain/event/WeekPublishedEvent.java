package com.frcalderon.shiftplanner.week.domain.event;

import java.util.List;
import java.util.UUID;

import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;

public record WeekPublishedEvent(UUID publicationId, UUID storeId, IsoWeek week, boolean republication,
		List<Recipient> recipients) {

	public enum Kind {
		SCHEDULE, NO_SHIFTS
	}

	public WeekPublishedEvent {
		recipients = List.copyOf(recipients);
	}

	// published and hours are null when the employee was removed from the week
	public record Recipient(UUID employeeId, Kind kind, PublishedEmployee published, AssignmentHours hours) {
	}

}
