package com.frcalderon.shiftplanner.schedule.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public class InvalidScheduleException extends DomainValidationException {

	public InvalidScheduleException(String field, String code, String message) {
		super(field, code, message);
	}

}
