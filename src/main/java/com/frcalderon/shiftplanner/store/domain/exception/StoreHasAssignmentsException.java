package com.frcalderon.shiftplanner.store.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class StoreHasAssignmentsException extends BusinessRuleViolationException {

	public StoreHasAssignmentsException(UUID id) {
		super("STORE_HAS_ASSIGNMENTS", "The store has weekly assignments and cannot be deleted", Map.of("id", id));
	}

}
