package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.domain.exception.StoreScheduleNotFoundException;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional
public class DeleteWeekScheduleUseCase {

	private final GetStoreUseCase getStore;
	private final StoreScheduleRepository schedules;
	private final WeekLockGuard weekLock;

	public DeleteWeekScheduleUseCase(GetStoreUseCase getStore, StoreScheduleRepository schedules,
			WeekLockGuard weekLock) {
		this.getStore = getStore;
		this.schedules = schedules;
		this.weekLock = weekLock;
	}

	public void delete(UUID storeId, IsoWeek week) {
		getStore.get(storeId);
		weekLock.ensureOpen(storeId, week);
		// TODO(#17): reject the removal when the default hours would conflict with existing shifts of that week
		if (!schedules.delete(storeId, week)) {
			throw new StoreScheduleNotFoundException(storeId, week);
		}
	}

}
