package com.frcalderon.shiftplanner.store.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.store.domain.Store;

public interface StoreRepository {

	Store save(Store store);

	Optional<Store> findById(UUID id);

	PageResult<Store> findAll(int page, int size);

	PageResult<Store> findAllByIds(Collection<UUID> ids, int page, int size);

	List<UUID> findExistingIds(Collection<UUID> ids);

	void delete(Store store);

}
