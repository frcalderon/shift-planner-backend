package com.frcalderon.shiftplanner.store.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.ExternalServiceUnavailableException;

public class ManagerDirectoryUnavailableException extends ExternalServiceUnavailableException {

	public ManagerDirectoryUnavailableException(Throwable cause) {
		super("The manager directory is unavailable", cause);
	}

}
