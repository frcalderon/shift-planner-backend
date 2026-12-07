package com.frcalderon.shiftplanner.employee.application.usecase;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeEmailTakenException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@Service
@Transactional
public class CreateEmployeeUseCase {

	private final EmployeeRepository employees;

	public CreateEmployeeUseCase(EmployeeRepository employees) {
		this.employees = employees;
	}

	public Employee create(String name, String email, BigDecimal defaultContractedHours) {
		Employee employee = new Employee(null, name, email, defaultContractedHours, null, null);
		if (employees.existsByEmail(email, null)) {
			throw new EmployeeEmailTakenException(email);
		}
		return employees.save(employee);
	}

}
