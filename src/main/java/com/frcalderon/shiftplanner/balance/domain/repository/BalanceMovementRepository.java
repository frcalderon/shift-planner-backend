package com.frcalderon.shiftplanner.balance.domain.repository;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;

public interface BalanceMovementRepository {

	BalanceMovement save(BalanceMovement movement);

}
