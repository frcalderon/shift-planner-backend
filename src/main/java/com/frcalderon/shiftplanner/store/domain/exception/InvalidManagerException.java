package com.frcalderon.shiftplanner.store.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public class InvalidManagerException extends DomainValidationException {

	public InvalidManagerException(String field, String code, String message) {
		super(field, code, message);
	}

}
