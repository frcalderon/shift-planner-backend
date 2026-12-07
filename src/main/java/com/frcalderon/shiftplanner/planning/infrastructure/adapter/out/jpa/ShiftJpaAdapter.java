package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.out.jpa.ConstraintViolations;

@Component
class ShiftJpaAdapter implements ShiftRepository {

	private static final String ASSIGNMENT_FK = "fk_shifts_assignment";

	private final ShiftJpaRepository repository;
	private final ShiftJpaMapper mapper;

	ShiftJpaAdapter(ShiftJpaRepository repository, ShiftJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public Shift save(Shift shift) {
		try {
			return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(shift)));
		}
		catch (DataIntegrityViolationException ex) {
			if (ConstraintViolations.isViolationOf(ex, ASSIGNMENT_FK)) {
				throw new AssignmentNotFoundException(shift.assignmentId());
			}
			throw ex;
		}
	}

	@Override
	public Optional<Shift> findById(UUID id) {
		return repository.findById(id).map(mapper::toDomain);
	}

	@Override
	public List<Shift> findByAssignmentId(UUID assignmentId) {
		return repository.findByAssignmentIdOrderByDayOfWeekAscStartTimeAscIdAsc(assignmentId).stream()
				.map(mapper::toDomain).toList();
	}

	@Override
	public List<Shift> findByAssignmentIds(Collection<UUID> assignmentIds) {
		if (assignmentIds.isEmpty()) {
			return List.of();
		}
		return repository.findByAssignmentIdInOrderByAssignmentIdAscDayOfWeekAscStartTimeAscIdAsc(assignmentIds).stream()
				.map(mapper::toDomain).toList();
	}

	@Override
	public List<Shift> findByEmployeeAndWeek(UUID employeeId, IsoWeek week) {
		return repository.findByEmployeeAndWeek(employeeId, week.year(), (short) week.week()).stream()
				.map(mapper::toDomain).toList();
	}

	@Override
	public void delete(Shift shift) {
		repository.delete(mapper.toEntity(shift));
		repository.flush();
	}

}
