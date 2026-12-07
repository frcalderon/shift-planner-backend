package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.time.DayOfWeek;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa.ShiftJpaRepository.ScheduledShiftRow;
import com.frcalderon.shiftplanner.schedule.domain.ScheduledShift;
import com.frcalderon.shiftplanner.schedule.domain.repository.ScheduledShiftsQuery;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@Component
class ScheduledShiftsJpaAdapter implements ScheduledShiftsQuery {

	private final ShiftJpaRepository repository;

	ScheduledShiftsJpaAdapter(ShiftJpaRepository repository) {
		this.repository = repository;
	}

	@Override
	public List<ScheduledShift> findByStoreFromWeek(UUID storeId, IsoWeek from) {
		return repository.findByStoreFromWeek(storeId, from.year(), (short) from.week()).stream()
				.map(ScheduledShiftsJpaAdapter::toDomain).toList();
	}

	@Override
	public List<ScheduledShift> findByStoreAndWeek(UUID storeId, IsoWeek week) {
		return repository.findByStoreAndWeek(storeId, week.year(), (short) week.week()).stream()
				.map(ScheduledShiftsJpaAdapter::toDomain).toList();
	}

	private static ScheduledShift toDomain(ScheduledShiftRow row) {
		return new ScheduledShift(row.getId(), new IsoWeek(row.getIsoYear(), row.getWeekNumber()),
				DayOfWeek.of(row.getDayOfWeek()), row.getStartTime(), row.getEndTime());
	}

}
