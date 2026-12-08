package com.frcalderon.shiftplanner.store.domain.repository;

import java.util.Set;
import java.util.UUID;

import com.frcalderon.shiftplanner.store.domain.ManagerId;

public interface ManagerStoreRepository {

	Set<UUID> findStoreIds(ManagerId managerId);

	void replaceStoreIds(ManagerId managerId, Set<UUID> storeIds);

}
