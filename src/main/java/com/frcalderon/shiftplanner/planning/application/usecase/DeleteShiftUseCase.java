package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.mapper.ShiftMapper;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;

@Service
@Transactional
public class DeleteShiftUseCase {

	private final ShiftRepository shifts;
	private final ShiftMapper shiftMapper;
	private final GetAssignmentUseCase getAssignment;
	private final WeekLockGuard weekLock;

	public DeleteShiftUseCase(ShiftRepository shifts, ShiftMapper shiftMapper, GetAssignmentUseCase getAssignment,
			WeekLockGuard weekLock) {
		this.shifts = shifts;
		this.shiftMapper = shiftMapper;
		this.getAssignment = getAssignment;
		this.weekLock = weekLock;
	}

	public void delete(UUID id, long version) {
		var existing = shifts.findById(id).orElseThrow(() -> new ShiftNotFoundException(id));
		var assignment = getAssignment.get(existing.assignmentId());
		var deleted = shiftMapper.toDeleted(existing, version);
		weekLock.ensureOpen(assignment.storeId(), assignment.week());
		shifts.delete(deleted);
	}

}
