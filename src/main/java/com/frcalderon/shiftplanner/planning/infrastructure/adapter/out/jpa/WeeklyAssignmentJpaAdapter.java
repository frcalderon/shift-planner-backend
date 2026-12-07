package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.EmployeeAlreadyAssignedException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.out.jpa.ConstraintViolations;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@Component
class WeeklyAssignmentJpaAdapter implements WeeklyAssignmentRepository {

	private static final String UNIQUE_WEEK_CONSTRAINT = "uq_weekly_assignments_store_employee_week";
	private static final String STORE_FK_CONSTRAINT = "fk_weekly_assignments_store";
	private static final String EMPLOYEE_FK_CONSTRAINT = "fk_weekly_assignments_employee";

	private final WeeklyAssignmentJpaRepository repository;
	private final WeeklyAssignmentJpaMapper mapper;

	WeeklyAssignmentJpaAdapter(WeeklyAssignmentJpaRepository repository, WeeklyAssignmentJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public WeeklyAssignment save(WeeklyAssignment assignment) {
		try {
			return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(assignment)));
		}
		catch (DataIntegrityViolationException ex) {
			if (ConstraintViolations.isViolationOf(ex, UNIQUE_WEEK_CONSTRAINT)) {
				throw new EmployeeAlreadyAssignedException(assignment.employeeId());
			}
			if (ConstraintViolations.isViolationOf(ex, STORE_FK_CONSTRAINT)) {
				throw new StoreNotFoundException(assignment.storeId());
			}
			if (ConstraintViolations.isViolationOf(ex, EMPLOYEE_FK_CONSTRAINT)) {
				throw new EmployeeNotFoundException(assignment.employeeId());
			}
			throw ex;
		}
	}

	@Override
	public Optional<WeeklyAssignment> findById(UUID id) {
		return repository.findById(id).map(mapper::toDomain);
	}

	@Override
	public List<WeeklyAssignment> findByStoreAndWeek(UUID storeId, IsoWeek week) {
		return repository.findByStoreIdAndIsoYearAndWeekNumberOrderById(storeId, week.year(), (short) week.week()).stream()
				.map(mapper::toDomain).toList();
	}

	@Override
	public boolean existsByStoreAndEmployeeAndWeek(UUID storeId, UUID employeeId, IsoWeek week) {
		return repository.existsByStoreIdAndEmployeeIdAndIsoYearAndWeekNumber(storeId, employeeId, week.year(),
				(short) week.week());
	}

	@Override
	public void lockByEmployeeAndWeek(UUID employeeId, IsoWeek week) {
		repository.lockByEmployeeAndWeek(employeeId, week.year(), (short) week.week());
	}

	@Override
	public void delete(WeeklyAssignment assignment) {
		repository.delete(mapper.toEntity(assignment));
		repository.flush();
	}

}
