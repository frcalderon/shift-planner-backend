package com.frcalderon.shiftplanner.store.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@ExtendWith(MockitoExtension.class)
class GetStoreUseCaseTest {

	@Mock
	private StoreRepository stores;

	@Test
	void returnsTheStore() {
		Store store = new Store(UUID.randomUUID(), "Centro", null, null);
		given(stores.findById(store.id())).willReturn(Optional.of(store));

		assertThat(new GetStoreUseCase(stores).get(store.id())).isEqualTo(store);
	}

	@Test
	void throwsWhenMissing() {
		UUID id = UUID.randomUUID();
		given(stores.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> new GetStoreUseCase(stores).get(id)).isInstanceOf(StoreNotFoundException.class);
	}

}
