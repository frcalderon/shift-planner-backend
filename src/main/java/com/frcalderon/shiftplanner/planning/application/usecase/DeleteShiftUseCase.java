package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.mapper.ShiftMapper;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;

@Service
@Transactional
public class DeleteShiftUseCase {

	private final ShiftRepository shifts;
	private final ShiftMapper shiftMapper;

	public DeleteShiftUseCase(ShiftRepository shifts, ShiftMapper shiftMapper) {
		this.shifts = shifts;
		this.shiftMapper = shiftMapper;
	}

	public void delete(UUID id, long version) {
		var existing = shifts.findById(id).orElseThrow(() -> new ShiftNotFoundException(id));
		shifts.delete(shiftMapper.toDeleted(existing, version));
	}

}
