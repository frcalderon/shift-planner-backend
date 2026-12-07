package com.frcalderon.shiftplanner.employee.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public class InvalidEmployeeException extends DomainValidationException {

	public InvalidEmployeeException(String field, String code, String message) {
		super(field, code, message);
	}

}
