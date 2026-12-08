package com.frcalderon.shiftplanner.store.application.usecase;

import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerStoreRepository;

@Service
@Transactional(readOnly = true)
public class GetManagerStoresUseCase {

	private final ManagerStoreRepository managerStores;

	public GetManagerStoresUseCase(ManagerStoreRepository managerStores) {
		this.managerStores = managerStores;
	}

	public Set<UUID> get(ManagerId managerId) {
		return managerStores.findStoreIds(managerId);
	}

}
