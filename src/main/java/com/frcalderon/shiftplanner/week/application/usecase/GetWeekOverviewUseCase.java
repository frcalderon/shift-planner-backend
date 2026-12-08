package com.frcalderon.shiftplanner.week.application.usecase;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.schedule.application.service.StoreScheduleResolver;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.week.domain.WeekOverview;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;
import com.frcalderon.shiftplanner.week.domain.repository.WeekPublicationRepository;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class GetWeekOverviewUseCase {

	private final GetStoreUseCase getStore;
	private final StoreScheduleResolver scheduleResolver;
	private final GetWeekPlanUseCase getWeekPlan;
	private final WeekClosureRepository closures;
	private final WeekPublicationRepository publications;
	private final ListEmployeesByIdUseCase listEmployees;

	public GetWeekOverviewUseCase(GetStoreUseCase getStore, StoreScheduleResolver scheduleResolver,
			GetWeekPlanUseCase getWeekPlan, WeekClosureRepository closures,
			WeekPublicationRepository publications, ListEmployeesByIdUseCase listEmployees) {
		this.getStore = getStore;
		this.scheduleResolver = scheduleResolver;
		this.getWeekPlan = getWeekPlan;
		this.closures = closures;
		this.publications = publications;
		this.listEmployees = listEmployees;
	}

	public WeekOverview get(UUID storeId, IsoWeek week) {
		getStore.get(storeId);
		var schedule = scheduleResolver.resolve(storeId, week);
		return WeekOverview.of(storeId, schedule, getWeekPlan.get(storeId, week), closures.find(storeId, week),
				publications.find(storeId, week), this::namesOf);
	}

	private Map<UUID, String> namesOf(List<UUID> ids) {
		return listEmployees.list(ids).stream().collect(Collectors.toMap(Employee::id, Employee::name));
	}

}
