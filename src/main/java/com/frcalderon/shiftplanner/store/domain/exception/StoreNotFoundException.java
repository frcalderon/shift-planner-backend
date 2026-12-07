package com.frcalderon.shiftplanner.store.domain.exception;

import java.util.UUID;

public class StoreNotFoundException extends RuntimeException {

	public StoreNotFoundException(UUID id) {
		super("Store not found: " + id);
	}

}
