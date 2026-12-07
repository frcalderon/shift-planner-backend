package com.frcalderon.shiftplanner.planning.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class EmployeeAlreadyAssignedException extends BusinessRuleViolationException {

	public EmployeeAlreadyAssignedException(UUID employeeId) {
		super("EMPLOYEE_ALREADY_ASSIGNED", "The employee is already assigned to this store for that week",
				Map.of("employeeId", employeeId));
	}

}
