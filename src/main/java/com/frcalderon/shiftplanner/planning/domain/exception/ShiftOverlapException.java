package com.frcalderon.shiftplanner.planning.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class ShiftOverlapException extends BusinessRuleViolationException {

	public ShiftOverlapException(UUID conflictingShiftId) {
		super("SHIFT_OVERLAP", "The shift overlaps another shift of the same employee that day",
				Map.of("conflictingShiftId", conflictingShiftId));
	}

}
