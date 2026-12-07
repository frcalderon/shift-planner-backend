package com.frcalderon.shiftplanner.store.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@Service
@Transactional(readOnly = true)
public class GetStoreUseCase {

	private final StoreRepository stores;

	public GetStoreUseCase(StoreRepository stores) {
		this.stores = stores;
	}

	public Store get(UUID id) {
		return stores.findById(id).orElseThrow(() -> new StoreNotFoundException(id));
	}

}
