package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;

@Service
@Transactional(readOnly = true)
public class GetAssignmentUseCase {

	private final WeeklyAssignmentRepository assignments;
	private final StoreAccessGuard guard;

	public GetAssignmentUseCase(WeeklyAssignmentRepository assignments, StoreAccessGuard guard) {
		this.assignments = assignments;
		this.guard = guard;
	}

	public WeeklyAssignment get(UUID id) {
		var assignment = assignments.findById(id).orElseThrow(() -> new AssignmentNotFoundException(id));
		guard.ensureCanAccess(assignment.storeId());
		return assignment;
	}

}
