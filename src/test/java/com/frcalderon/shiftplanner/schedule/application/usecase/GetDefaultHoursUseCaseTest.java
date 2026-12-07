package com.frcalderon.shiftplanner.schedule.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@ExtendWith(MockitoExtension.class)
class GetDefaultHoursUseCaseTest {

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private StoreDefaultHoursRepository defaultHours;

	@InjectMocks
	private GetDefaultHoursUseCase useCase;

	private final UUID storeId = UUID.randomUUID();

	@Test
	void returnsConfiguredHours() {
		var hours = new WeeklyHours(Arrays.stream(DayOfWeek.values())
				.map(d -> DayHours.open(d, LocalTime.of(9, 0), LocalTime.of(18, 0))).toList());
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(defaultHours.findByStoreId(storeId)).willReturn(Optional.of(hours));

		assertThat(useCase.get(storeId)).isEqualTo(hours);
	}

	@Test
	void returnsSevenClosedDaysWhenNotConfigured() {
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(defaultHours.findByStoreId(storeId)).willReturn(Optional.empty());

		assertThat(useCase.get(storeId)).isEqualTo(WeeklyHours.allClosed());
	}

	@Test
	void throwsWhenStoreIsMissing() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase.get(storeId)).isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(defaultHours);
	}

}
