package com.frcalderon.shiftplanner.schedule.domain.exception;

import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;

public class StoreScheduleNotFoundException extends ResourceNotFoundException {

	public StoreScheduleNotFoundException(UUID storeId, IsoWeek week) {
		super("Schedule not found for store " + storeId + " in week " + week.year() + "-W" + week.week());
	}

}
