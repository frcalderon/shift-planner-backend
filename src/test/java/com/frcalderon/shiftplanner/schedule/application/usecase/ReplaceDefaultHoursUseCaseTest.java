package com.frcalderon.shiftplanner.schedule.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@ExtendWith(MockitoExtension.class)
class ReplaceDefaultHoursUseCaseTest {

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private StoreDefaultHoursRepository defaultHours;

	@InjectMocks
	private ReplaceDefaultHoursUseCase useCase;

	private final UUID storeId = UUID.randomUUID();

	@Test
	void savesAndReturnsTheHours() {
		var hours = WeeklyHours.allClosed();
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));

		assertThat(useCase.replace(storeId, hours)).isEqualTo(hours);
		verify(defaultHours).replace(storeId, hours);
	}

	@Test
	void throwsWhenStoreIsMissing() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase.replace(storeId, WeeklyHours.allClosed()))
				.isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(defaultHours);
	}

}
