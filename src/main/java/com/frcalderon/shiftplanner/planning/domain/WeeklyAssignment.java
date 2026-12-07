package com.frcalderon.shiftplanner.planning.domain;

import java.math.BigDecimal;
import java.util.UUID;

import com.frcalderon.shiftplanner.planning.domain.exception.InvalidAssignmentException;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public record WeeklyAssignment(UUID id, UUID storeId, UUID employeeId, IsoWeek week, BigDecimal contractedHours,
		Audit audit) {

	public static final BigDecimal MAX_CONTRACTED_HOURS = BigDecimal.valueOf(168);

	public WeeklyAssignment {
		if (contractedHours == null) {
			throw new InvalidAssignmentException("contractedHours", "NotNull", "contractedHours must not be null");
		}
		if (contractedHours.signum() < 0) {
			throw new InvalidAssignmentException("contractedHours", "Min", "contractedHours must not be negative");
		}
		if (contractedHours.compareTo(MAX_CONTRACTED_HOURS) > 0) {
			throw new InvalidAssignmentException("contractedHours", "Max",
					"contractedHours must not exceed " + MAX_CONTRACTED_HOURS);
		}
		if (contractedHours.stripTrailingZeros().scale() > 2) {
			throw new InvalidAssignmentException("contractedHours", "Scale",
					"contractedHours must have at most 2 decimals");
		}
		contractedHours = contractedHours.setScale(2);
	}

}
