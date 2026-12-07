package com.frcalderon.shiftplanner.employee.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@Service
@Transactional(readOnly = true)
public class GetEmployeeUseCase {

	private final EmployeeRepository employees;

	public GetEmployeeUseCase(EmployeeRepository employees) {
		this.employees = employees;
	}

	public Employee get(UUID id) {
		return employees.findById(id).orElseThrow(() -> new EmployeeNotFoundException(id));
	}

}
