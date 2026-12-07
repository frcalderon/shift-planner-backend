package com.frcalderon.shiftplanner.schedule.domain.exception;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class ScheduleConflictsWithShiftsException extends BusinessRuleViolationException {

	public ScheduleConflictsWithShiftsException(List<UUID> shiftIds) {
		super("SCHEDULE_CONFLICTS_WITH_SHIFTS", "The opening hours leave existing shifts outside of them",
				Map.of("shiftIds", List.copyOf(shiftIds)));
	}

}
