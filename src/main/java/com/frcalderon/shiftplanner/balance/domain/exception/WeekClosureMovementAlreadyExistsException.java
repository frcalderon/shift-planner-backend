package com.frcalderon.shiftplanner.balance.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class WeekClosureMovementAlreadyExistsException extends BusinessRuleViolationException {

	public WeekClosureMovementAlreadyExistsException(UUID employeeId, UUID storeId, int year, int week) {
		super("WEEK_CLOSURE_MOVEMENT_ALREADY_EXISTS", "The employee was already consolidated for that store and week",
				Map.of("employeeId", employeeId, "storeId", storeId, "year", year, "week", week));
	}

}
