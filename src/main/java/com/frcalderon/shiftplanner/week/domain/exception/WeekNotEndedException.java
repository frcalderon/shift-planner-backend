package com.frcalderon.shiftplanner.week.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class WeekNotEndedException extends BusinessRuleViolationException {

	public WeekNotEndedException(UUID storeId, IsoWeek week) {
		super("WEEK_NOT_ENDED", "The week has not ended yet",
				Map.of("storeId", storeId, "year", week.year(), "week", week.week()));
	}

}
