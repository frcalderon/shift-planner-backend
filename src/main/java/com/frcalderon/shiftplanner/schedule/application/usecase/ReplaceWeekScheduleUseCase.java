package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.application.service.ScheduleChangeGuard;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional
public class ReplaceWeekScheduleUseCase {

	private final GetStoreUseCase getStore;
	private final StoreScheduleRepository schedules;
	private final WeekLockGuard weekLock;
	private final ScheduleChangeGuard changeGuard;

	public ReplaceWeekScheduleUseCase(GetStoreUseCase getStore, StoreScheduleRepository schedules,
			WeekLockGuard weekLock, ScheduleChangeGuard changeGuard) {
		this.getStore = getStore;
		this.schedules = schedules;
		this.weekLock = weekLock;
		this.changeGuard = changeGuard;
	}

	public WeeklyHours replace(UUID storeId, IsoWeek week, WeeklyHours hours) {
		getStore.get(storeId);
		weekLock.ensureOpen(storeId, week);
		changeGuard.checkWeekOverride(storeId, week, hours);
		schedules.replace(storeId, week, hours);
		return hours;
	}

}
