package com.frcalderon.shiftplanner.balance.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.balance.application.usecase.CreateBalanceAdjustmentUseCase;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.BalanceApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.BalanceAdjustmentResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.CreateBalanceAdjustmentRequest;

@RestController
class BalanceController implements BalanceApi {

	private final CreateBalanceAdjustmentUseCase createBalanceAdjustmentUseCase;
	private final BalanceRestMapper mapper;

	BalanceController(CreateBalanceAdjustmentUseCase createBalanceAdjustmentUseCase, BalanceRestMapper mapper) {
		this.createBalanceAdjustmentUseCase = createBalanceAdjustmentUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<BalanceAdjustmentResponse> createBalanceAdjustment(UUID employeeId,
			CreateBalanceAdjustmentRequest request) {
		var result = createBalanceAdjustmentUseCase.create(employeeId, request.getHours(), request.getReason());
		return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(result));
	}

}
