package com.frcalderon.shiftplanner.store.application;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.exception.StoresNotFoundException;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerStoreRepository;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

// Separate bean so the Keycloak call of the use case stays outside the database transaction
@Service
@Transactional
public class ManagerStoresReplacer {

	private final ManagerStoreRepository managerStores;
	private final StoreRepository stores;

	public ManagerStoresReplacer(ManagerStoreRepository managerStores, StoreRepository stores) {
		this.managerStores = managerStores;
		this.stores = stores;
	}

	public Set<UUID> replace(ManagerId managerId, Set<UUID> storeIds) {
		var missing = new HashSet<>(storeIds);
		missing.removeAll(stores.findExistingIds(storeIds));
		if (!missing.isEmpty()) {
			throw new StoresNotFoundException(missing);
		}
		managerStores.replaceStoreIds(managerId, storeIds);
		return managerStores.findStoreIds(managerId);
	}

}
