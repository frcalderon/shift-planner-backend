package com.frcalderon.shiftplanner.store.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;
import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;
import com.frcalderon.shiftplanner.store.domain.Store;

@ExtendWith(MockitoExtension.class)
class ListStoresUseCaseTest {

	@Mock
	private StoreAccessGuard guard;

	@Mock
	private StoreRepository stores;

	@Test
	void delegatesThePagination() {
		PageResult<Store> page = new PageResult<>(List.of(new Store(null, "Alpha", null, null)), 1, 2, 3);
		given(stores.findAll(1, 2)).willReturn(page);

		assertThat(new ListStoresUseCase(stores, guard).list(1, 2)).isEqualTo(page);
	}

	@Test
	void aRestrictedUserOnlySeesTheirStores() {
		var allowed = Set.of(UUID.randomUUID());
		PageResult<Store> page = new PageResult<>(List.of(new Store(null, "Alpha", null, null)), 0, 20, 1);
		given(guard.restrictedStoreIds()).willReturn(Optional.of(allowed));
		given(stores.findAllByIds(allowed, 0, 20)).willReturn(page);

		assertThat(new ListStoresUseCase(stores, guard).list(0, 20)).isEqualTo(page);
		verify(stores, never()).findAll(anyInt(), anyInt());
	}

}
