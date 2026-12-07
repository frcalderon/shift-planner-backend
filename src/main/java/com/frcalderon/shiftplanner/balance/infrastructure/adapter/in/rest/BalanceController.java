package com.frcalderon.shiftplanner.balance.infrastructure.adapter.in.rest;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.balance.application.usecase.CreateBalanceAdjustmentUseCase;
import com.frcalderon.shiftplanner.balance.application.usecase.ListBalanceMovementsUseCase;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.BalanceApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.BalanceAdjustmentResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.BalanceMovementPage;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.CreateBalanceAdjustmentRequest;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOnly;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;

@RestController
@AdminOrManager
class BalanceController implements BalanceApi {

	private final CreateBalanceAdjustmentUseCase createBalanceAdjustmentUseCase;
	private final ListBalanceMovementsUseCase listBalanceMovementsUseCase;
	private final BalanceRestMapper mapper;

	BalanceController(CreateBalanceAdjustmentUseCase createBalanceAdjustmentUseCase,
			ListBalanceMovementsUseCase listBalanceMovementsUseCase, BalanceRestMapper mapper) {
		this.createBalanceAdjustmentUseCase = createBalanceAdjustmentUseCase;
		this.listBalanceMovementsUseCase = listBalanceMovementsUseCase;
		this.mapper = mapper;
	}

	@Override
	@AdminOnly
	public ResponseEntity<BalanceAdjustmentResponse> createBalanceAdjustment(UUID employeeId,
			CreateBalanceAdjustmentRequest request) {
		var result = createBalanceAdjustmentUseCase.create(employeeId, request.getHours(), request.getReason());
		return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(result));
	}

	@Override
	public ResponseEntity<BalanceMovementPage> listBalanceMovements(UUID employeeId, Integer page, Integer size,
			String type, LocalDate from, LocalDate to) {
		var result = listBalanceMovementsUseCase.list(employeeId, parseType(type), from, to, page, size);
		return ResponseEntity.ok(mapper.toPage(result));
	}

	private static BalanceMovementType parseType(String type) {
		if (type == null) {
			return null;
		}
		try {
			return BalanceMovementType.valueOf(type);
		}
		catch (IllegalArgumentException ex) {
			throw new InvalidBalanceMovementException("type", "InvalidValue",
					"type must be one of " + Arrays.stream(BalanceMovementType.values()).map(Enum::name).collect(Collectors.joining(", ")));
		}
	}

}
