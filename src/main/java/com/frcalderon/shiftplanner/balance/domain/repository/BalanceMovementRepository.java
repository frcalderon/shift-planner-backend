package com.frcalderon.shiftplanner.balance.domain.repository;

import java.time.Instant;
import java.util.UUID;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

public interface BalanceMovementRepository {

	BalanceMovement save(BalanceMovement movement);

	PageResult<BalanceMovement> findByEmployee(UUID employeeId, BalanceMovementType type, Instant fromInclusive,
			Instant toExclusive, int page, int size);

}
