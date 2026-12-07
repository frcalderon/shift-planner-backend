package com.frcalderon.shiftplanner.planning.domain.exception;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Map;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class ShiftOutsideStoreHoursException extends BusinessRuleViolationException {

	public ShiftOutsideStoreHoursException(DayOfWeek day, LocalTime opensAt, LocalTime closesAt) {
		super("SHIFT_OUTSIDE_STORE_HOURS", "The shift is outside the opening hours of the store that day",
				Map.of("dayOfWeek", day.getValue(), "opensAt", opensAt.toString(), "closesAt", closesAt.toString()));
	}

}
