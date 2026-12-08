package com.frcalderon.shiftplanner.week.domain.repository;

import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.WeekPublication;

public interface WeekPublicationRepository {

	Optional<WeekPublication> find(UUID storeId, IsoWeek week);

	// replaces the previous publication of the week (same id) with its snapshot
	WeekPublication save(WeekPublication publication);

}
