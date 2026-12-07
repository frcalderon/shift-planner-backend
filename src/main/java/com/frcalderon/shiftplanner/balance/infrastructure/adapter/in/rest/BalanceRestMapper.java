package com.frcalderon.shiftplanner.balance.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase.Result;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.BalanceAdjustmentResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.BalanceMovementResponse;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface BalanceRestMapper {

	BalanceAdjustmentResponse toResponse(Result result);

	@Mapping(target = "hours", source = "hoursAmount")
	BalanceMovementResponse toResponse(BalanceMovement movement);

	default OffsetDateTime toOffset(Instant instant) {
		return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
	}

}
