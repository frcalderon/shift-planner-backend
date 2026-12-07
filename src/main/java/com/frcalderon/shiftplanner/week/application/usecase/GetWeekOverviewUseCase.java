package com.frcalderon.shiftplanner.week.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.schedule.application.service.StoreScheduleResolver;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.week.domain.WeekOverview;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class GetWeekOverviewUseCase {

	private final GetStoreUseCase getStore;
	private final StoreScheduleResolver scheduleResolver;
	private final GetWeekPlanUseCase getWeekPlan;

	public GetWeekOverviewUseCase(GetStoreUseCase getStore, StoreScheduleResolver scheduleResolver,
			GetWeekPlanUseCase getWeekPlan) {
		this.getStore = getStore;
		this.scheduleResolver = scheduleResolver;
		this.getWeekPlan = getWeekPlan;
	}

	public WeekOverview get(UUID storeId, IsoWeek week) {
		getStore.get(storeId);
		var schedule = scheduleResolver.resolve(storeId, week);
		return WeekOverview.of(storeId, schedule, getWeekPlan.get(storeId, week));
	}

}
