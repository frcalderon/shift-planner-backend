package com.frcalderon.shiftplanner.schedule.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.application.service.StoreScheduleResolver;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional(readOnly = true)
public class GetEffectiveScheduleUseCase {

	private final GetStoreUseCase getStore;
	private final StoreScheduleResolver resolver;

	public GetEffectiveScheduleUseCase(GetStoreUseCase getStore, StoreScheduleResolver resolver) {
		this.getStore = getStore;
		this.resolver = resolver;
	}

	public EffectiveSchedule get(UUID storeId, IsoWeek week) {
		getStore.get(storeId);
		return resolver.resolve(storeId, week);
	}

}
