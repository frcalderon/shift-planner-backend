package com.frcalderon.shiftplanner.schedule.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.schedule.application.service.ScheduleChangeGuard;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.exception.ScheduleConflictsWithShiftsException;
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

	@Mock
	private ScheduleChangeGuard changeGuard;

	@InjectMocks
	private ReplaceDefaultHoursUseCase useCase;

	private final UUID storeId = UUID.randomUUID();

	@Test
	void savesAndReturnsTheHours() {
		var hours = WeeklyHours.allClosed();
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));

		assertThat(useCase.replace(storeId, hours)).isEqualTo(hours);
		var order = inOrder(changeGuard, defaultHours);
		order.verify(changeGuard).checkDefaultHours(storeId, hours);
		order.verify(defaultHours).replace(storeId, hours);
	}

	@Test
	void conflictsWithShiftsPreventTheChange() {
		var hours = WeeklyHours.allClosed();
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		doThrow(new ScheduleConflictsWithShiftsException(List.of(UUID.randomUUID()))).when(changeGuard)
				.checkDefaultHours(storeId, hours);

		assertThatThrownBy(() -> useCase.replace(storeId, hours))
				.isInstanceOf(ScheduleConflictsWithShiftsException.class);
		verifyNoInteractions(defaultHours);
	}

	@Test
	void throwsWhenStoreIsMissing() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase.replace(storeId, WeeklyHours.allClosed()))
				.isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(defaultHours, changeGuard);
	}

}
