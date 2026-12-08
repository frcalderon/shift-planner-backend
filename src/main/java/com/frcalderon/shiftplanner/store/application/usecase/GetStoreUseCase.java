package com.frcalderon.shiftplanner.store.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@Service
@Transactional(readOnly = true)
public class GetStoreUseCase {

	private final StoreRepository stores;
	private final StoreAccessGuard guard;

	public GetStoreUseCase(StoreRepository stores, StoreAccessGuard guard) {
		this.stores = stores;
		this.guard = guard;
	}

	public Store get(UUID id) {
		guard.ensureCanAccess(id);
		return stores.findById(id).orElseThrow(() -> new StoreNotFoundException(id));
	}

}
