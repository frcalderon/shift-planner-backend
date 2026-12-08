package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ManagerStoreJpaRepository extends JpaRepository<ManagerStoreJpaEntity, ManagerStoreId> {

	@Modifying
	@Query(value = "insert into manager_stores (manager_id, store_id, created_by) values (:managerId, :storeId, :by)"
			+ " on conflict do nothing", nativeQuery = true)
	void insertIfAbsent(String managerId, UUID storeId, String by);

	List<ManagerStoreJpaEntity> findByManagerId(String managerId);

	@Modifying
	@Query("delete from ManagerStoreJpaEntity m where m.managerId = :managerId")
	void deleteAllByManagerId(String managerId);

	@Modifying
	@Query("delete from ManagerStoreJpaEntity m where m.managerId = :managerId and m.storeId not in :keep")
	void deleteByManagerIdAndStoreIdNotIn(String managerId, Collection<UUID> keep);

}
