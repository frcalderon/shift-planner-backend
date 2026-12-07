package com.frcalderon.shiftplanner.planning.application.usecase;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.mapper.WeeklyAssignmentMapper;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;

@Service
@Transactional
public class UpdateAssignmentUseCase {

	private final WeeklyAssignmentRepository assignments;
	private final WeeklyAssignmentMapper assignmentMapper;

	public UpdateAssignmentUseCase(WeeklyAssignmentRepository assignments, WeeklyAssignmentMapper assignmentMapper) {
		this.assignments = assignments;
		this.assignmentMapper = assignmentMapper;
	}

	public WeeklyAssignment update(UUID id, long version, BigDecimal contractedHours) {
		var existing = assignments.findById(id).orElseThrow(() -> new AssignmentNotFoundException(id));
		return assignments.save(assignmentMapper.toUpdated(existing, contractedHours, version));
	}

}
