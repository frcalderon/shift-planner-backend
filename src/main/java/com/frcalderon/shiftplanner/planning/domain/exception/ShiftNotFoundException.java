package com.frcalderon.shiftplanner.planning.domain.exception;

import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;

public class ShiftNotFoundException extends ResourceNotFoundException {

	public ShiftNotFoundException(UUID id) {
		super("Shift not found: " + id);
	}

}
