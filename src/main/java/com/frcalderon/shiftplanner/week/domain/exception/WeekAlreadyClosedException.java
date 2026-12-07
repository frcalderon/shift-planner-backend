package com.frcalderon.shiftplanner.week.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class WeekAlreadyClosedException extends BusinessRuleViolationException {

	public WeekAlreadyClosedException(UUID storeId, IsoWeek week) {
		super("WEEK_ALREADY_CLOSED", "The week is already closed",
				Map.of("storeId", storeId, "year", week.year(), "week", week.week()));
	}

}
