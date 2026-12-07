package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface BalanceMovementJpaMapper {

	BalanceMovement toDomain(BalanceMovementJpaEntity entity);

	BalanceMovementJpaEntity toEntity(BalanceMovement movement);

}
