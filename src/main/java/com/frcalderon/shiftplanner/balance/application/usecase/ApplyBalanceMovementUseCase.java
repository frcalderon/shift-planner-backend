package com.frcalderon.shiftplanner.balance.application.usecase;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.repository.BalanceMovementRepository;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@Service
@Transactional
public class ApplyBalanceMovementUseCase {

	private final EmployeeRepository employees;
	private final BalanceMovementRepository movements;

	public ApplyBalanceMovementUseCase(EmployeeRepository employees, BalanceMovementRepository movements) {
		this.employees = employees;
		this.movements = movements;
	}

	public Result apply(BalanceMovement movement) {
		employees.findById(movement.employeeId()).orElseThrow(() -> new EmployeeNotFoundException(movement.employeeId()));
		BalanceMovement saved = movements.save(movement);
		BigDecimal currentBalance = employees.addToBalance(movement.employeeId(), movement.hoursAmount());
		return new Result(saved, currentBalance);
	}

	public record Result(BalanceMovement movement, BigDecimal currentBalance) {
	}

}
