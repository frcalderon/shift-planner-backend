package com.frcalderon.shiftplanner.planning.domain.exception;

import java.util.HashMap;
import java.util.UUID;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class ShiftOverlapException extends BusinessRuleViolationException {

	/** A null {@code conflictingStoreId} means the current user cannot see the store of the conflicting shift. */
	public ShiftOverlapException(Shift conflicting, UUID conflictingStoreId, String conflictingStoreName) {
		super("SHIFT_OVERLAP", "The shift overlaps another shift of the same employee that day",
				properties(conflicting, conflictingStoreId, conflictingStoreName));
	}

	private static HashMap<String, Object> properties(Shift conflicting, UUID storeId, String storeName) {
		var properties = new HashMap<String, Object>();
		properties.put("conflictingShiftId", conflicting.id());
		properties.put("conflictingDayOfWeek", conflicting.day().getValue());
		properties.put("conflictingStartTime", conflicting.startTime().toString());
		properties.put("conflictingEndTime", conflicting.endTime().toString());
		properties.put("conflictingStoreHidden", storeId == null);
		if (storeId != null) {
			properties.put("conflictingStoreId", storeId);
			properties.put("conflictingStoreName", storeName);
		}
		return properties;
	}

}
