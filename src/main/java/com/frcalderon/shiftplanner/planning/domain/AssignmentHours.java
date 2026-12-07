package com.frcalderon.shiftplanner.planning.domain;

import java.math.BigDecimal;

public record AssignmentHours(BigDecimal contractedHours, BigDecimal plannedHours) {

	public BigDecimal difference() {
		return plannedHours.subtract(contractedHours);
	}

}
