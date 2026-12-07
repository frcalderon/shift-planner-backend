package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;

@Service
@Transactional(readOnly = true)
public class GetAssignmentUseCase {

	private final WeeklyAssignmentRepository assignments;

	public GetAssignmentUseCase(WeeklyAssignmentRepository assignments) {
		this.assignments = assignments;
	}

	public WeeklyAssignment get(UUID id) {
		return assignments.findById(id).orElseThrow(() -> new AssignmentNotFoundException(id));
	}

}
