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
public class DeleteStoreUseCase {

	private final StoreRepository stores;
	private final StoreMapper storeMapper;

	public DeleteStoreUseCase(StoreRepository stores, StoreMapper storeMapper) {
		this.stores = stores;
		this.storeMapper = storeMapper;
	}

	public void delete(UUID id, long version) {
		// TODO(#13): 409 si la tienda tiene asignaciones
		Store existing = stores.findById(id).orElseThrow(() -> new StoreNotFoundException(id));
		stores.delete(storeMapper.toDeleted(existing, version));
	}

}
