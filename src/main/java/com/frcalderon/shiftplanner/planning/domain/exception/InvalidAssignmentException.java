package com.frcalderon.shiftplanner.planning.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public class InvalidAssignmentException extends DomainValidationException {

	public InvalidAssignmentException(String field, String code, String message) {
		super(field, code, message);
	}

}
