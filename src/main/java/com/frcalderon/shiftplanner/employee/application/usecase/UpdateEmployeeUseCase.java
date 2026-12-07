package com.frcalderon.shiftplanner.employee.application.usecase;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.application.mapper.EmployeeMapper;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeEmailTakenException;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@Service
@Transactional
public class UpdateEmployeeUseCase {

	private final EmployeeRepository employees;
	private final EmployeeMapper employeeMapper;

	public UpdateEmployeeUseCase(EmployeeRepository employees, EmployeeMapper employeeMapper) {
		this.employees = employees;
		this.employeeMapper = employeeMapper;
	}

	public Employee update(UUID id, long version, String name, String email, BigDecimal defaultContractedHours) {
		Employee existing = employees.findById(id).orElseThrow(() -> new EmployeeNotFoundException(id));
		Employee updated = employeeMapper.toUpdated(existing, name, email, defaultContractedHours, version);
		if (employees.existsByEmail(email, id)) {
			throw new EmployeeEmailTakenException(email);
		}
		return employees.save(updated);
	}

}
