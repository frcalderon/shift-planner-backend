package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.exception.WeekClosureMovementAlreadyExistsException;
import com.frcalderon.shiftplanner.balance.domain.repository.BalanceMovementRepository;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.out.jpa.ConstraintViolations;

@Component
class BalanceMovementJpaAdapter implements BalanceMovementRepository {

	private static final String EMPLOYEE_FK = "fk_balance_movements_employee";
	private static final String WEEK_CLOSURE_UNIQUE = "uq_balance_movements_week_closure";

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
			if (ConstraintViolations.isViolationOf(ex, EMPLOYEE_FK)) {
				throw new EmployeeNotFoundException(movement.employeeId());
			}
			if (ConstraintViolations.isViolationOf(ex, WEEK_CLOSURE_UNIQUE)) {
				throw new WeekClosureMovementAlreadyExistsException(movement.employeeId(), movement.storeId(),
						movement.year(), movement.weekNumber());
			}
			throw ex;
		}
	}

	@Override
	public PageResult<BalanceMovement> findByEmployee(UUID employeeId, BalanceMovementType type, Instant fromInclusive,
			Instant toExclusive, int page, int size) {
		Page<BalanceMovementJpaEntity> result = repository.findAll(
				BalanceMovementSpecifications.of(employeeId, type, fromInclusive, toExclusive), PageRequest.of(page, size));
		return new PageResult<>(result.map(mapper::toDomain).getContent(), result.getNumber(), result.getSize(),
				result.getTotalElements());
	}

}
