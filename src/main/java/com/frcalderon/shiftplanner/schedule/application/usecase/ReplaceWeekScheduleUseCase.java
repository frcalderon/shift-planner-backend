package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional
public class ReplaceWeekScheduleUseCase {

	private final GetStoreUseCase getStore;
	private final StoreScheduleRepository schedules;

	public ReplaceWeekScheduleUseCase(GetStoreUseCase getStore, StoreScheduleRepository schedules) {
		this.getStore = getStore;
		this.schedules = schedules;
	}

	public WeeklyHours replace(UUID storeId, IsoWeek week, WeeklyHours hours) {
		getStore.get(storeId);
		// TODO(#17): reject the change when it conflicts with existing shifts of that week
		// TODO(#22): reject the change when the week is locked
		schedules.replace(storeId, week, hours);
		return hours;
	}

}
