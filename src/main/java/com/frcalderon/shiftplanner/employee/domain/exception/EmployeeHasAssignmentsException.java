package com.frcalderon.shiftplanner.employee.domain.exception;

import java.util.Map;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class EmployeeHasAssignmentsException extends BusinessRuleViolationException {

	public EmployeeHasAssignmentsException(UUID id) {
		super("EMPLOYEE_HAS_ASSIGNMENTS", "The employee has weekly assignments and cannot be deleted",
				Map.of("id", id));
	}

}
