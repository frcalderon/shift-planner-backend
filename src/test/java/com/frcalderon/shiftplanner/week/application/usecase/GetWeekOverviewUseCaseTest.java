package com.frcalderon.shiftplanner.week.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.schedule.application.service.StoreScheduleResolver;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;
import com.frcalderon.shiftplanner.week.domain.WeekOverview;
import com.frcalderon.shiftplanner.week.domain.WeekPublication;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;
import com.frcalderon.shiftplanner.week.domain.repository.WeekPublicationRepository;

@ExtendWith(MockitoExtension.class)
class GetWeekOverviewUseCaseTest {

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private StoreScheduleResolver scheduleResolver;

	@Mock
	private GetWeekPlanUseCase getWeekPlan;

	@Mock
	private WeekClosureRepository closures;

	@Mock
	private WeekPublicationRepository publications;

	@Mock
	private ListEmployeesByIdUseCase listEmployees;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	private GetWeekOverviewUseCase useCase() {
		return new GetWeekOverviewUseCase(getStore, scheduleResolver, getWeekPlan, closures, publications, listEmployees);
	}

	@Test
	void checksTheStoreThenResolvesTheScheduleAndBuildsTheOverview() {
		var schedule = new EffectiveSchedule(week, EffectiveSchedule.Source.OVERRIDE, WeeklyHours.allClosed());
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(scheduleResolver.resolve(storeId, week)).willReturn(schedule);
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.empty());

		var overview = useCase().get(storeId, week);

		assertThat(overview.storeId()).isEqualTo(storeId);
		assertThat(overview.schedule()).isSameAs(schedule);
		assertThat(overview.totals().plannedHours()).isEqualTo(new BigDecimal("0.00"));
		var order = inOrder(getStore, scheduleResolver, getWeekPlan);
		order.verify(getStore).get(storeId);
		order.verify(scheduleResolver).resolve(storeId, week);
		order.verify(getWeekPlan).get(storeId, week);
		verifyNoInteractions(listEmployees);
	}

	@Test
	void resolvesTheNamesOfRemovedEmployeesInOneBatchOnlyWhenThereAreSome() {
		var removedId = UUID.randomUUID();
		var publication = new WeekPublication(UUID.randomUUID(), storeId, week, Instant.parse("2026-10-15T09:00:00Z"),
				"admin", List.of(new PublishedEmployee(removedId, new BigDecimal("5"), List.of())));
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(scheduleResolver.resolve(storeId, week))
				.willReturn(new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT, WeeklyHours.allClosed()));
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.of(publication));
		given(listEmployees.list(List.of(removedId))).willReturn(List.of(new Employee(removedId, "Marta", "m@example.com",
				new BigDecimal("5"), BigDecimal.ZERO, null)));

		var overview = useCase().get(storeId, week);

		assertThat(overview.changedSincePublication()).isTrue();
		assertThat(overview.removedEmployees()).containsExactly(new WeekOverview.RemovedEmployee(removedId, "Marta"));
		verify(listEmployees, times(1)).list(anyCollection());
	}

	@Test
	void includesTheClosureOfAClosedWeek() {
		var closure = new WeekClosure(UUID.randomUUID(), storeId, week, Instant.parse("2026-10-26T08:00:00Z"), "admin");
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(scheduleResolver.resolve(storeId, week))
				.willReturn(new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT, WeeklyHours.allClosed()));
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		given(closures.find(storeId, week)).willReturn(Optional.of(closure));
		given(publications.find(storeId, week)).willReturn(Optional.empty());

		assertThat(useCase().get(storeId, week).closure()).contains(closure);
	}

	@Test
	void unknownStoreIsReportedWithoutReadingAnythingElse() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase().get(storeId, week)).isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(scheduleResolver, getWeekPlan, closures, publications, listEmployees);
	}

}
