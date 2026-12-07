package com.frcalderon.shiftplanner.employee.infrastructure.adapter.out.jpa;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeEmailTakenException;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeHasBalanceMovementsException;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

@Component
class EmployeeJpaAdapter implements EmployeeRepository {

	private static final String UNIQUE_EMAIL_CONSTRAINT = "uq_employees_email_lower";
	private static final String BALANCE_MOVEMENTS_FK = "fk_balance_movements_employee";

	private final EmployeeJpaRepository repository;
	private final EmployeeJpaMapper mapper;

	EmployeeJpaAdapter(EmployeeJpaRepository repository, EmployeeJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public Employee save(Employee employee) {
		try {
			return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(employee)));
		}
		catch (DataIntegrityViolationException ex) {
			if (violates(ex, UNIQUE_EMAIL_CONSTRAINT)) {
				throw new EmployeeEmailTakenException(employee.email());
			}
			throw ex;
		}
	}

	@Override
	public Optional<Employee> findById(UUID id) {
		return repository.findById(id).map(mapper::toDomain);
	}

	@Override
	public PageResult<Employee> findAll(int page, int size) {
		Page<EmployeeJpaEntity> result = repository.findAll(EmployeeSpecifications.orderedByNameAndId(),
				PageRequest.of(page, size));
		return new PageResult<>(result.map(mapper::toDomain).getContent(), result.getNumber(),
				result.getSize(), result.getTotalElements());
	}

	@Override
	public boolean existsByEmail(String email, UUID excludedId) {
		return excludedId == null
				? repository.existsByEmail(email)
				: repository.existsByEmailExcludingId(email, excludedId);
	}

	@Override
	public void delete(Employee employee) {
		try {
			repository.delete(mapper.toEntity(employee));
			repository.flush();
		}
		catch (DataIntegrityViolationException ex) {
			if (violates(ex, BALANCE_MOVEMENTS_FK)) {
				throw new EmployeeHasBalanceMovementsException(employee.id());
			}
			throw ex;
		}
	}

	@Override
	public BigDecimal addToBalance(UUID id, BigDecimal delta) {
		if (repository.addToBalance(id, delta) == 0) {
			throw new EmployeeNotFoundException(id);
		}
		return repository.findCurrentBalanceById(id);
	}

	private static boolean violates(DataIntegrityViolationException ex, String constraint) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof ConstraintViolationException violation
					&& constraint.equals(violation.getConstraintName())) {
				return true;
			}
		}
		return false;
	}

}
