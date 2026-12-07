package com.frcalderon.shiftplanner.employee.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.application.mapper.EmployeeMapper;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@Service
@Transactional
public class DeleteEmployeeUseCase {

	private final EmployeeRepository employees;
	private final EmployeeMapper employeeMapper;

	public DeleteEmployeeUseCase(EmployeeRepository employees, EmployeeMapper employeeMapper) {
		this.employees = employees;
		this.employeeMapper = employeeMapper;
	}

	public void delete(UUID id, long version) {
		// TODO(#13, #20): 409 si el empleado tiene asignaciones o movimientos de saldo
		Employee existing = employees.findById(id).orElseThrow(() -> new EmployeeNotFoundException(id));
		employees.delete(employeeMapper.toDeleted(existing, version));
	}

}
