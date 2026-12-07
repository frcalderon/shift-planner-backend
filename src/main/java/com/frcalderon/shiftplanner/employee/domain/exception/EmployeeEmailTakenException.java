package com.frcalderon.shiftplanner.employee.domain.exception;

import java.util.Map;

import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;

public class EmployeeEmailTakenException extends BusinessRuleViolationException {

	public EmployeeEmailTakenException(String email) {
		super("EMPLOYEE_EMAIL_TAKEN", "An employee with this email already exists", Map.of("email", email));
	}

}
