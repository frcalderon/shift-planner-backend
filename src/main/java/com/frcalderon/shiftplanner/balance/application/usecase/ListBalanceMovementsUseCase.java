package com.frcalderon.shiftplanner.balance.application.usecase;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;
import com.frcalderon.shiftplanner.balance.domain.repository.BalanceMovementRepository;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

@Service
@Transactional(readOnly = true)
public class ListBalanceMovementsUseCase {

	private final EmployeeRepository employees;
	private final BalanceMovementRepository movements;
	private final ZoneId zone;

	public ListBalanceMovementsUseCase(EmployeeRepository employees, BalanceMovementRepository movements, ZoneId zone) {
		this.employees = employees;
		this.movements = movements;
		this.zone = zone;
	}

	public PageResult<BalanceMovement> list(UUID employeeId, BalanceMovementType type, LocalDate from, LocalDate to,
			int page, int size) {
		if (from != null && to != null && from.isAfter(to)) {
			throw new InvalidBalanceMovementException("from", "InvalidRange", "from must not be after to");
		}
		employees.findById(employeeId).orElseThrow(() -> new EmployeeNotFoundException(employeeId));
		Instant fromInclusive = from == null ? null : from.atStartOfDay(zone).toInstant();
		Instant toExclusive = to == null ? null : to.plusDays(1).atStartOfDay(zone).toInstant();
		return movements.findByEmployee(employeeId, type, fromInclusive, toExclusive, page, size);
	}

}
