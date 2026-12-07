package com.frcalderon.shiftplanner.store.domain.repository;

import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.store.domain.Store;

public interface StoreRepository {

	Store save(Store store);

	Optional<Store> findById(UUID id);

	PageResult<Store> findAll(int page, int size);

	void delete(Store store);

}
