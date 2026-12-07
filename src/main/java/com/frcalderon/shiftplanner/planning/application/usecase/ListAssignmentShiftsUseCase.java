package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;

@Service
@Transactional(readOnly = true)
public class ListAssignmentShiftsUseCase {

	private final GetAssignmentUseCase getAssignment;
	private final ShiftRepository shifts;

	public ListAssignmentShiftsUseCase(GetAssignmentUseCase getAssignment, ShiftRepository shifts) {
		this.getAssignment = getAssignment;
		this.shifts = shifts;
	}

	public List<Shift> list(UUID assignmentId) {
		getAssignment.get(assignmentId);
		return shifts.findByAssignmentId(assignmentId);
	}

}
