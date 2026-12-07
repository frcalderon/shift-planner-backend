package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

	public ReplaceWeekScheduleUseCase(GetStoreUseCase getStore, StoreScheduleRepository schedules,
			WeekLockGuard weekLock) {
		this.getStore = getStore;
		this.schedules = schedules;
		this.weekLock = weekLock;
	}

	public WeeklyHours replace(UUID storeId, IsoWeek week, WeeklyHours hours) {
		getStore.get(storeId);
		weekLock.ensureOpen(storeId, week);
		// TODO(#17): reject the change when it conflicts with existing shifts of that week
		schedules.replace(storeId, week, hours);
		return hours;
	}

}
