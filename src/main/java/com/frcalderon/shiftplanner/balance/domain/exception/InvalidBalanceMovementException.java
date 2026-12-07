package com.frcalderon.shiftplanner.balance.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public class InvalidBalanceMovementException extends DomainValidationException {

	public InvalidBalanceMovementException(String field, String code, String message) {
		super(field, code, message);
	}

}
