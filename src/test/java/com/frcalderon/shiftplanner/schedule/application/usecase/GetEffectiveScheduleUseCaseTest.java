package com.frcalderon.shiftplanner.schedule.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.schedule.application.service.StoreScheduleResolver;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@ExtendWith(MockitoExtension.class)
class GetEffectiveScheduleUseCaseTest {

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private StoreScheduleResolver resolver;

	@InjectMocks
	private GetEffectiveScheduleUseCase useCase;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	@Test
	void returnsTheResolvedSchedule() {
		var schedule = new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT, WeeklyHours.allClosed());
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(resolver.resolve(storeId, week)).willReturn(schedule);

		assertThat(useCase.get(storeId, week)).isEqualTo(schedule);
	}

	@Test
	void throwsWhenStoreIsMissing() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase.get(storeId, week)).isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(resolver);
	}

}
