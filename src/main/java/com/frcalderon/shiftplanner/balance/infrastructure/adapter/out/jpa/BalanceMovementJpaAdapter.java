package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.repository.BalanceMovementRepository;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;

@Component
class BalanceMovementJpaAdapter implements BalanceMovementRepository {

	private static final String EMPLOYEE_FK = "fk_balance_movements_employee";

	private final BalanceMovementJpaRepository repository;
	private final BalanceMovementJpaMapper mapper;

	BalanceMovementJpaAdapter(BalanceMovementJpaRepository repository, BalanceMovementJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public BalanceMovement save(BalanceMovement movement) {
		if (movement.id() != null) {
			throw new IllegalArgumentException("balance movements are immutable: id must be null");
		}
		try {
			return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(movement)));
		}
		catch (DataIntegrityViolationException ex) {
			if (violatesEmployeeFk(ex)) {
				throw new EmployeeNotFoundException(movement.employeeId());
			}
			throw ex;
		}
	}

	private static boolean violatesEmployeeFk(DataIntegrityViolationException ex) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof ConstraintViolationException violation
					&& EMPLOYEE_FK.equals(violation.getConstraintName())) {
				return true;
			}
		}
		return false;
	}

}
