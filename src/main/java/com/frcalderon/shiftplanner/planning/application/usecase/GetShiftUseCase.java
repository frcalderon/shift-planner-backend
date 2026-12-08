package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;

@Service
@Transactional(readOnly = true)
public class GetShiftUseCase {

	private final ShiftRepository shifts;
	private final GetAssignmentUseCase getAssignment;

	public GetShiftUseCase(ShiftRepository shifts, GetAssignmentUseCase getAssignment) {
		this.shifts = shifts;
		this.getAssignment = getAssignment;
	}

	public Shift get(UUID id) {
		var shift = shifts.findById(id).orElseThrow(() -> new ShiftNotFoundException(id));
		getAssignment.get(shift.assignmentId());
		return shift;
	}

}
