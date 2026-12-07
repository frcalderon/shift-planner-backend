package com.frcalderon.shiftplanner.store.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;
import com.frcalderon.shiftplanner.store.domain.Store;

@ExtendWith(MockitoExtension.class)
class ListStoresUseCaseTest {

	@Mock
	private StoreRepository stores;

	@Test
	void delegatesThePagination() {
		PageResult<Store> page = new PageResult<>(List.of(new Store(null, "Alpha", null, null)), 1, 2, 3);
		given(stores.findAll(1, 2)).willReturn(page);

		assertThat(new ListStoresUseCase(stores).list(1, 2)).isEqualTo(page);
	}

}
