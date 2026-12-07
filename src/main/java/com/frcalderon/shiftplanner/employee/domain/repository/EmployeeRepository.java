package com.frcalderon.shiftplanner.employee.domain.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

public interface EmployeeRepository {

	Employee save(Employee employee);

	Optional<Employee> findById(UUID id);

	List<Employee> findAllById(Collection<UUID> ids);

	PageResult<Employee> findAll(int page, int size);

	boolean existsByEmail(String email, UUID excludedId);

	void delete(Employee employee);

	BigDecimal addToBalance(UUID id, BigDecimal delta);

}
