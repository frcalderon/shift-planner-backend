package com.frcalderon.shiftplanner.week.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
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

import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.schedule.application.service.StoreScheduleResolver;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;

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

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	private GetWeekOverviewUseCase useCase() {
		return new GetWeekOverviewUseCase(getStore, scheduleResolver, getWeekPlan, closures);
	}

	@Test
	void checksTheStoreThenResolvesTheScheduleAndBuildsTheOverview() {
		var schedule = new EffectiveSchedule(week, EffectiveSchedule.Source.OVERRIDE, WeeklyHours.allClosed());
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(scheduleResolver.resolve(storeId, week)).willReturn(schedule);
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		given(closures.find(storeId, week)).willReturn(Optional.empty());

		var overview = useCase().get(storeId, week);

		assertThat(overview.storeId()).isEqualTo(storeId);
		assertThat(overview.schedule()).isSameAs(schedule);
		assertThat(overview.totals().plannedHours()).isEqualTo(new BigDecimal("0.00"));
		var order = inOrder(getStore, scheduleResolver, getWeekPlan);
		order.verify(getStore).get(storeId);
		order.verify(scheduleResolver).resolve(storeId, week);
		order.verify(getWeekPlan).get(storeId, week);
	}

	@Test
	void includesTheClosureOfAClosedWeek() {
		var closure = new WeekClosure(UUID.randomUUID(), storeId, week, Instant.parse("2026-10-26T08:00:00Z"), "admin");
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(scheduleResolver.resolve(storeId, week))
				.willReturn(new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT, WeeklyHours.allClosed()));
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		given(closures.find(storeId, week)).willReturn(Optional.of(closure));

		assertThat(useCase().get(storeId, week).closure()).contains(closure);
	}

	@Test
	void unknownStoreIsReportedWithoutReadingAnythingElse() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase().get(storeId, week)).isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(scheduleResolver, getWeekPlan, closures);
	}

}
