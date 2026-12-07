package com.frcalderon.shiftplanner.employee.application.usecase;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@Service
@Transactional(readOnly = true)
public class ListEmployeesByIdUseCase {

	private final EmployeeRepository employees;

	public ListEmployeesByIdUseCase(EmployeeRepository employees) {
		this.employees = employees;
	}

	public List<Employee> list(Collection<UUID> ids) {
		return employees.findAllById(ids);
	}

}
