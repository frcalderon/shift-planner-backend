package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional
public class ReplaceDefaultHoursUseCase {

	private final GetStoreUseCase getStore;
	private final StoreDefaultHoursRepository defaultHours;

	public ReplaceDefaultHoursUseCase(GetStoreUseCase getStore, StoreDefaultHoursRepository defaultHours) {
		this.getStore = getStore;
		this.defaultHours = defaultHours;
	}

	public WeeklyHours replace(UUID storeId, WeeklyHours hours) {
		getStore.get(storeId);
		// TODO(#17): reject the change when it conflicts with existing shifts (it affects every future week without override)
		// #17: ignore the weeks returned by WeekLockGuard.closedWeeks when looking for conflicts; the change itself is allowed
		defaultHours.replace(storeId, hours);
		return hours;
	}

}
