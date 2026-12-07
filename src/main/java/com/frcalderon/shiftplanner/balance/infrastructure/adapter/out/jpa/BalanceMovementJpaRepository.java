package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface BalanceMovementJpaRepository extends JpaRepository<BalanceMovementJpaEntity, UUID> {
}
