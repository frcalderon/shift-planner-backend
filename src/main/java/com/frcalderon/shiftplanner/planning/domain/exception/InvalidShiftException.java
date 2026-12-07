package com.frcalderon.shiftplanner.planning.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public class InvalidShiftException extends DomainValidationException {

	public InvalidShiftException(String field, String code, String message) {
		super(field, code, message);
	}

}
