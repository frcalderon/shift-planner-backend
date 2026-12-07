package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.exception.StoreScheduleNotFoundException;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional(readOnly = true)
public class GetWeekScheduleUseCase {

	private final GetStoreUseCase getStore;
	private final StoreScheduleRepository schedules;

	public GetWeekScheduleUseCase(GetStoreUseCase getStore, StoreScheduleRepository schedules) {
		this.getStore = getStore;
		this.schedules = schedules;
	}

	public WeeklyHours get(UUID storeId, IsoWeek week) {
		getStore.get(storeId);
		return schedules.find(storeId, week).orElseThrow(() -> new StoreScheduleNotFoundException(storeId, week));
	}

}
