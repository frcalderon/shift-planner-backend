package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.PlannedHours;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;

@Service
@Transactional(readOnly = true)
public class GetAssignmentHoursUseCase {

	private final GetAssignmentUseCase getAssignment;
	private final ShiftRepository shifts;

	public GetAssignmentHoursUseCase(GetAssignmentUseCase getAssignment, ShiftRepository shifts) {
		this.getAssignment = getAssignment;
		this.shifts = shifts;
	}

	public AssignmentHours get(UUID assignmentId) {
		var assignment = getAssignment.get(assignmentId);
		return new AssignmentHours(assignment.contractedHours(),
				PlannedHours.of(shifts.findByAssignmentId(assignmentId)));
	}

}
