package com.frcalderon.shiftplanner.store.application.usecase;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@Service
@Transactional
public class CreateStoreUseCase {

	private final StoreRepository stores;

	public CreateStoreUseCase(StoreRepository stores) {
		this.stores = stores;
	}

	public Store create(String name, String address) {
		return stores.save(new Store(null, name, address, null));
	}

}
