package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional(readOnly = true)
public class GetDefaultHoursUseCase {

	private final GetStoreUseCase getStore;
	private final StoreDefaultHoursRepository defaultHours;

	public GetDefaultHoursUseCase(GetStoreUseCase getStore, StoreDefaultHoursRepository defaultHours) {
		this.getStore = getStore;
		this.defaultHours = defaultHours;
	}

	public WeeklyHours get(UUID storeId) {
		getStore.get(storeId);
		return defaultHours.findByStoreId(storeId).orElseGet(WeeklyHours::allClosed);
	}

}
