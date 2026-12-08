package com.frcalderon.shiftplanner.store.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreAccessDeniedException;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@ExtendWith(MockitoExtension.class)
class GetStoreUseCaseTest {

	@Mock
	private StoreAccessGuard guard;

	@Mock
	private StoreRepository stores;

	@Test
	void returnsTheStore() {
		Store store = new Store(UUID.randomUUID(), "Centro", null, null);
		given(stores.findById(store.id())).willReturn(Optional.of(store));

		assertThat(new GetStoreUseCase(stores, guard).get(store.id())).isEqualTo(store);
	}

	@Test
	void throwsWhenMissing() {
		UUID id = UUID.randomUUID();
		given(stores.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> new GetStoreUseCase(stores, guard).get(id)).isInstanceOf(StoreNotFoundException.class);
	}

	@Test
	void checksAccessBeforeLookingTheStoreUp() {
		UUID id = UUID.randomUUID();
		doThrow(new StoreAccessDeniedException()).when(guard).ensureCanAccess(id);

		assertThatThrownBy(() -> new GetStoreUseCase(stores, guard).get(id)).isInstanceOf(StoreAccessDeniedException.class);
		verifyNoInteractions(stores);
	}

}
