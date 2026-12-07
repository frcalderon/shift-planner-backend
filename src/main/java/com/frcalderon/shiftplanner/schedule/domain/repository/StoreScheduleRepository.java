package com.frcalderon.shiftplanner.schedule.domain.repository;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public interface StoreScheduleRepository {

	Optional<WeeklyHours> find(UUID storeId, IsoWeek week);

	Set<IsoWeek> findOverrideWeeksFrom(UUID storeId, IsoWeek from);

	void replace(UUID storeId, IsoWeek week, WeeklyHours hours);

	boolean delete(UUID storeId, IsoWeek week);

}
