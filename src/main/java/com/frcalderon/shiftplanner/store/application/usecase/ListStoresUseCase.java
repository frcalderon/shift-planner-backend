package com.frcalderon.shiftplanner.store.application.usecase;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;
import com.frcalderon.shiftplanner.store.domain.Store;

@Service
@Transactional(readOnly = true)
public class ListStoresUseCase {

	private final StoreRepository stores;
	private final StoreAccessGuard guard;

	public ListStoresUseCase(StoreRepository stores, StoreAccessGuard guard) {
		this.stores = stores;
		this.guard = guard;
	}

	public PageResult<Store> list(int page, int size) {
		return guard.restrictedStoreIds()
				.map(allowed -> stores.findAllByIds(allowed, page, size))
				.orElseGet(() -> stores.findAll(page, size));
	}

}
