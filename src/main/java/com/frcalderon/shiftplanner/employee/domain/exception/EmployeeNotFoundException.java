package com.frcalderon.shiftplanner.employee.domain.exception;

import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;

public class EmployeeNotFoundException extends ResourceNotFoundException {

	public EmployeeNotFoundException(UUID id) {
		super("Employee not found: " + id);
	}

}
