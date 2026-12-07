package com.frcalderon.shiftplanner.shared.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public class WeekClosedException extends BusinessRuleViolationException {

	public WeekClosedException(UUID storeId, IsoWeek week) {
		super("WEEK_CLOSED", "The week is closed and cannot be changed",
				Map.of("storeId", storeId, "year", week.year(), "week", week.week()));
	}

}
