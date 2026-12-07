package com.frcalderon.shiftplanner.planning.domain.exception;

import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;

public class AssignmentNotFoundException extends ResourceNotFoundException {

	public AssignmentNotFoundException(UUID id) {
		super("Assignment not found: " + id);
	}

}
