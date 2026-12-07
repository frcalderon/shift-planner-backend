package com.frcalderon.shiftplanner.store.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.store.application.mapper.StoreMapper;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@Service
@Transactional
public class UpdateStoreUseCase {

	private final StoreRepository stores;
	private final StoreMapper storeMapper;

	public UpdateStoreUseCase(StoreRepository stores, StoreMapper storeMapper) {
		this.stores = stores;
		this.storeMapper = storeMapper;
	}

	public Store update(UUID id, long version, String name, String address) {
		Store existing = stores.findById(id).orElseThrow(() -> new StoreNotFoundException(id));
		return stores.save(storeMapper.toUpdated(existing, name, address, version));
	}

}
