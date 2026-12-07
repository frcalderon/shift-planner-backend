package com.frcalderon.shiftplanner.week.domain;

import java.util.List;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;

public record WeekClosureResult(WeekClosure closure, List<BalanceMovement> movements) {

	public WeekClosureResult {
		movements = List.copyOf(movements);
	}

}
