package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.mapper.WeeklyAssignmentMapper;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;

@Service
@Transactional
public class DeleteAssignmentUseCase {

	private final WeeklyAssignmentRepository assignments;
	private final WeeklyAssignmentMapper assignmentMapper;

	public DeleteAssignmentUseCase(WeeklyAssignmentRepository assignments, WeeklyAssignmentMapper assignmentMapper) {
		this.assignments = assignments;
		this.assignmentMapper = assignmentMapper;
	}

	public void delete(UUID id, long version) {
		var existing = assignments.findById(id).orElseThrow(() -> new AssignmentNotFoundException(id));
		assignments.delete(assignmentMapper.toDeleted(existing, version));
	}

}
