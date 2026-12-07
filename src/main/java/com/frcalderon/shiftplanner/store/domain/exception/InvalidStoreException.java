package com.frcalderon.shiftplanner.store.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public class InvalidStoreException extends DomainValidationException {

	public InvalidStoreException(String field, String code, String message) {
		super(field, code, message);
	}

}
