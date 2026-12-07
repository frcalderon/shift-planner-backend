package com.frcalderon.shiftplanner.schedule.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.exception.StoreScheduleNotFoundException;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@ExtendWith(MockitoExtension.class)
class WeekScheduleUseCasesTest {

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private StoreScheduleRepository schedules;

	@Mock
	private WeekLockGuard weekLock;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	private void storeExists() {
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
	}

	private void storeMissing() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));
	}

	@Test
	void getReturnsTheOverride() {
		storeExists();
		given(schedules.find(storeId, week)).willReturn(Optional.of(WeeklyHours.allClosed()));

		assertThat(new GetWeekScheduleUseCase(getStore, schedules).get(storeId, week))
				.isEqualTo(WeeklyHours.allClosed());
	}

	@Test
	void getThrowsWhenThereIsNoOverride() {
		storeExists();
		given(schedules.find(storeId, week)).willReturn(Optional.empty());

		assertThatThrownBy(() -> new GetWeekScheduleUseCase(getStore, schedules).get(storeId, week))
				.isInstanceOf(StoreScheduleNotFoundException.class);
	}

	@Test
	void getThrowsWhenStoreIsMissing() {
		storeMissing();

		assertThatThrownBy(() -> new GetWeekScheduleUseCase(getStore, schedules).get(storeId, week))
				.isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(schedules);
	}

	@Test
	void replaceSavesAndReturnsTheHours() {
		storeExists();

		var result = new ReplaceWeekScheduleUseCase(getStore, schedules, weekLock).replace(storeId, week, WeeklyHours.allClosed());

		assertThat(result).isEqualTo(WeeklyHours.allClosed());
		verify(schedules).replace(storeId, week, WeeklyHours.allClosed());
	}

	@Test
	void replaceThrowsWhenStoreIsMissing() {
		storeMissing();

		assertThatThrownBy(() -> new ReplaceWeekScheduleUseCase(getStore, schedules, weekLock).replace(storeId, week,
				WeeklyHours.allClosed())).isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(schedules);
	}

	@Test
	void replaceAndDeleteOfAClosedWeekAreRejectedAfterTheStoreCheckAndBeforeWriting() {
		storeExists();
		doThrow(new WeekClosedException(storeId, week)).when(weekLock).ensureOpen(storeId, week);

		assertThatThrownBy(() -> new ReplaceWeekScheduleUseCase(getStore, schedules, weekLock).replace(storeId, week,
				WeeklyHours.allClosed())).isInstanceOf(WeekClosedException.class);
		assertThatThrownBy(() -> new DeleteWeekScheduleUseCase(getStore, schedules, weekLock).delete(storeId, week))
				.isInstanceOf(WeekClosedException.class);
		verifyNoInteractions(schedules);
	}

	@Test
	void deleteRemovesTheOverride() {
		storeExists();
		given(schedules.delete(storeId, week)).willReturn(true);

		new DeleteWeekScheduleUseCase(getStore, schedules, weekLock).delete(storeId, week);

		verify(schedules).delete(storeId, week);
	}

	@Test
	void deleteThrowsWhenThereIsNoOverride() {
		storeExists();
		given(schedules.delete(storeId, week)).willReturn(false);

		assertThatThrownBy(() -> new DeleteWeekScheduleUseCase(getStore, schedules, weekLock).delete(storeId, week))
				.isInstanceOf(StoreScheduleNotFoundException.class);
	}

	@Test
	void deleteThrowsWhenStoreIsMissing() {
		storeMissing();

		assertThatThrownBy(() -> new DeleteWeekScheduleUseCase(getStore, schedules, weekLock).delete(storeId, week))
				.isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(schedules);
	}

}
