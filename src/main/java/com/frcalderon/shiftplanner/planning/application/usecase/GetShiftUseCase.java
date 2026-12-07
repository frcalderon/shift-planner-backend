package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;

@Service
@Transactional(readOnly = true)
public class GetShiftUseCase {

	private final ShiftRepository shifts;

	public GetShiftUseCase(ShiftRepository shifts) {
		this.shifts = shifts;
	}

	public Shift get(UUID id) {
		return shifts.findById(id).orElseThrow(() -> new ShiftNotFoundException(id));
	}

}
