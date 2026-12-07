package com.frcalderon.shiftplanner.store.domain.exception;

import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;

public class StoreNotFoundException extends ResourceNotFoundException {

	public StoreNotFoundException(UUID id) {
		super("Store not found: " + id);
	}

}
