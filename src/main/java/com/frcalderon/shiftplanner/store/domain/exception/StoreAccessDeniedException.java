package com.frcalderon.shiftplanner.store.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.AccessDeniedDomainException;

public class StoreAccessDeniedException extends AccessDeniedDomainException {

	public StoreAccessDeniedException() {
		super("You do not have access to this store.");
	}

}
