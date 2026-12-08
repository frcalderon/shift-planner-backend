package com.frcalderon.shiftplanner.store.domain.exception;

import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;
import com.frcalderon.shiftplanner.store.domain.ManagerId;

public class ManagerNotFoundException extends ResourceNotFoundException {

	public ManagerNotFoundException(ManagerId id) {
		super("Manager not found: " + id.value());
	}

}
