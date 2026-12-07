package com.frcalderon.shiftplanner.store.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class StoreHasBalanceMovementsException extends BusinessRuleViolationException {

	public StoreHasBalanceMovementsException(UUID storeId) {
		super("STORE_HAS_BALANCE_MOVEMENTS", "The store has balance movements and cannot be deleted",
				Map.of("storeId", storeId.toString()));
	}

}
