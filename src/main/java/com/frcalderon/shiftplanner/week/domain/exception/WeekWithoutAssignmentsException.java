package com.frcalderon.shiftplanner.week.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class WeekWithoutAssignmentsException extends BusinessRuleViolationException {

	public WeekWithoutAssignmentsException(UUID storeId, IsoWeek week) {
		super("WEEK_WITHOUT_ASSIGNMENTS", "The week has no assignments to publish",
				Map.of("storeId", storeId, "year", week.year(), "week", week.week()));
	}

}
