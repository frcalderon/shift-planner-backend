package com.frcalderon.shiftplanner.schedule.domain.repository;

import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;

public interface StoreDefaultHoursRepository {

	Optional<WeeklyHours> findByStoreId(UUID storeId);

	void replace(UUID storeId, WeeklyHours hours);

}
