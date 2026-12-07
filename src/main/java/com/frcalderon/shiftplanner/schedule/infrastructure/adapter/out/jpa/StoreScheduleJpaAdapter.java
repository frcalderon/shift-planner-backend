package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.out.jpa;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@Component
class StoreScheduleJpaAdapter implements StoreScheduleRepository {

	private final StoreScheduleJpaRepository repository;
	private final StoreScheduleJpaMapper mapper;

	StoreScheduleJpaAdapter(StoreScheduleJpaRepository repository, StoreScheduleJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public Optional<WeeklyHours> find(UUID storeId, IsoWeek week) {
		var rows = repository.findByIdStoreIdAndIdIsoYearAndIdWeekNumberOrderByIdDayOfWeek(storeId, week.year(),
				(short) week.week());
		return rows.isEmpty() ? Optional.empty() : Optional.of(mapper.toDomain(rows));
	}

	@Override
	public Set<IsoWeek> findOverrideWeeksFrom(UUID storeId, IsoWeek from) {
		return repository.findOverrideWeeksFrom(storeId, from.year(), (short) from.week()).stream()
				.map(week -> new IsoWeek(week.getIsoYear(), week.getWeekNumber())).collect(Collectors.toSet());
	}

	@Override
	public void replace(UUID storeId, IsoWeek week, WeeklyHours hours) {
		for (DayHours day : hours.days()) {
			repository.upsert(storeId, week.year(), (short) week.week(), (short) day.day().getValue(), day.closed(),
					day.opensAt(), day.closesAt());
		}
	}

	@Override
	public boolean delete(UUID storeId, IsoWeek week) {
		return repository.deleteWeek(storeId, week.year(), (short) week.week()) > 0;
	}

}
