package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.application.service.ScheduleChangeGuard;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional
public class ReplaceDefaultHoursUseCase {

	private final GetStoreUseCase getStore;
	private final StoreDefaultHoursRepository defaultHours;
	private final ScheduleChangeGuard changeGuard;

	public ReplaceDefaultHoursUseCase(GetStoreUseCase getStore, StoreDefaultHoursRepository defaultHours,
			ScheduleChangeGuard changeGuard) {
		this.getStore = getStore;
		this.defaultHours = defaultHours;
		this.changeGuard = changeGuard;
	}

	public WeeklyHours replace(UUID storeId, WeeklyHours hours) {
		getStore.get(storeId);
		changeGuard.checkDefaultHours(storeId, hours);
		defaultHours.replace(storeId, hours);
		return hours;
	}

}
