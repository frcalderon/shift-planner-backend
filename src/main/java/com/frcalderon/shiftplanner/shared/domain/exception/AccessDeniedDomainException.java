package com.frcalderon.shiftplanner.shared.domain.exception;

public abstract class AccessDeniedDomainException extends RuntimeException {

	protected AccessDeniedDomainException(String message) {
		super(message);
	}

}
