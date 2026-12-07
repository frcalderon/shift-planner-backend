package com.frcalderon.shiftplanner.balance.application.usecase;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase.Result;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;

@Service
public class CreateBalanceAdjustmentUseCase {

	private final ApplyBalanceMovementUseCase applyMovement;

	public CreateBalanceAdjustmentUseCase(ApplyBalanceMovementUseCase applyMovement) {
		this.applyMovement = applyMovement;
	}

	public Result create(UUID employeeId, BigDecimal hours, String reason) {
		return applyMovement.apply(new BalanceMovement(null, employeeId, hours, BalanceMovementType.MANUAL_ADJUSTMENT,
				reason, null, null, null, null, null));
	}

}
