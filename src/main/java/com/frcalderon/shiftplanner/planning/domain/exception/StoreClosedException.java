package com.frcalderon.shiftplanner.planning.domain.exception;

import java.time.DayOfWeek;
import java.util.Map;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class StoreClosedException extends BusinessRuleViolationException {

	public StoreClosedException(DayOfWeek day) {
		super("STORE_CLOSED", "The store is closed on that day", Map.of("dayOfWeek", day.getValue()));
	}

}
