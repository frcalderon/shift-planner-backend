package com.frcalderon.shiftplanner.store.application.usecase;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;
import com.frcalderon.shiftplanner.store.domain.Store;

@Service
@Transactional(readOnly = true)
public class ListStoresUseCase {

	private final StoreRepository stores;

	public ListStoresUseCase(StoreRepository stores) {
		this.stores = stores;
	}

	public PageResult<Store> list(int page, int size) {
		return stores.findAll(page, size);
	}

}
