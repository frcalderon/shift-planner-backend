package com.frcalderon.shiftplanner.schedule.domain.repository;

import java.util.List;
import java.util.UUID;

import com.frcalderon.shiftplanner.schedule.domain.ScheduledShift;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public interface ScheduledShiftsQuery {

	List<ScheduledShift> findByStoreFromWeek(UUID storeId, IsoWeek from);

	List<ScheduledShift> findByStoreAndWeek(UUID storeId, IsoWeek week);

}
