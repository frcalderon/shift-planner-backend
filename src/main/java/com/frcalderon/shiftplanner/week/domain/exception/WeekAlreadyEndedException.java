package com.frcalderon.shiftplanner.week.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class WeekAlreadyEndedException extends BusinessRuleViolationException {

	public WeekAlreadyEndedException(UUID storeId, IsoWeek week) {
		super("WEEK_ALREADY_ENDED", "The week has already ended and cannot be published",
				Map.of("storeId", storeId, "year", week.year(), "week", week.week()));
	}

}
