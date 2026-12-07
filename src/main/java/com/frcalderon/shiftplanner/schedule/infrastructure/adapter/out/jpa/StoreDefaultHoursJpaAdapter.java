package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.out.jpa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;

@Component
class StoreDefaultHoursJpaAdapter implements StoreDefaultHoursRepository {

	private final StoreDefaultHoursJpaRepository repository;
	private final StoreDefaultHoursJpaMapper mapper;

	StoreDefaultHoursJpaAdapter(StoreDefaultHoursJpaRepository repository, StoreDefaultHoursJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public Optional<WeeklyHours> findByStoreId(UUID storeId) {
		var rows = repository.findByIdStoreIdOrderByIdDayOfWeek(storeId);
		return rows.isEmpty() ? Optional.empty() : Optional.of(mapper.toDomain(rows));
	}

	@Override
	public void replace(UUID storeId, WeeklyHours hours) {
		for (DayHours day : hours.days()) {
			repository.upsert(storeId, (short) day.day().getValue(), day.closed(), day.opensAt(), day.closesAt());
		}
	}

}
