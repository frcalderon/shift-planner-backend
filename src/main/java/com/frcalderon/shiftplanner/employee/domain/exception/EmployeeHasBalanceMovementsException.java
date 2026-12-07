package com.frcalderon.shiftplanner.employee.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class EmployeeHasBalanceMovementsException extends BusinessRuleViolationException {

	public EmployeeHasBalanceMovementsException(UUID employeeId) {
		super("EMPLOYEE_HAS_BALANCE_MOVEMENTS", "The employee has balance movements and cannot be deleted",
				Map.of("employeeId", employeeId.toString()));
	}

}
