package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface StoreJpaRepository extends JpaRepository<StoreJpaEntity, UUID>, JpaSpecificationExecutor<StoreJpaEntity> {

}
