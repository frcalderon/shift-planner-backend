package com.frcalderon.shiftplanner.planning.application.usecase;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.mapper.WeeklyAssignmentMapper;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;

@Service
@Transactional
public class UpdateAssignmentUseCase {

	private final WeeklyAssignmentRepository assignments;
	private final WeeklyAssignmentMapper assignmentMapper;
	private final WeekLockGuard weekLock;
	private final StoreAccessGuard guard;

	public UpdateAssignmentUseCase(WeeklyAssignmentRepository assignments, WeeklyAssignmentMapper assignmentMapper,
			WeekLockGuard weekLock, StoreAccessGuard guard) {
		this.guard = guard;
		this.assignments = assignments;
		this.assignmentMapper = assignmentMapper;
		this.weekLock = weekLock;
	}

	public WeeklyAssignment update(UUID id, long version, BigDecimal contractedHours) {
		var existing = assignments.findById(id).orElseThrow(() -> new AssignmentNotFoundException(id));
		guard.ensureCanAccess(existing.storeId());
		var updated = assignmentMapper.toUpdated(existing, contractedHours, version);
		weekLock.ensureOpen(existing.storeId(), existing.week());
		return assignments.save(updated);
	}

}
