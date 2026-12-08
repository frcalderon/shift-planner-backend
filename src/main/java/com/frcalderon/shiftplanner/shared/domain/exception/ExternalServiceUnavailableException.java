package com.frcalderon.shiftplanner.shared.domain.exception;

public abstract class ExternalServiceUnavailableException extends RuntimeException {

	protected ExternalServiceUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}

}
