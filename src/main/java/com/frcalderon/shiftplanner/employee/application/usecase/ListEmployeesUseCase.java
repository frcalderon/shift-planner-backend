package com.frcalderon.shiftplanner.employee.application.usecase;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

@Service
@Transactional(readOnly = true)
public class ListEmployeesUseCase {

	private final EmployeeRepository employees;

	public ListEmployeesUseCase(EmployeeRepository employees) {
		this.employees = employees;
	}

	public PageResult<Employee> list(int page, int size) {
		return employees.findAll(page, size);
	}

}
