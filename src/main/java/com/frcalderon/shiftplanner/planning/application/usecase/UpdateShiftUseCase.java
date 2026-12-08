package com.frcalderon.shiftplanner.planning.application.usecase;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.mapper.ShiftMapper;
import com.frcalderon.shiftplanner.planning.application.rule.ShiftRules;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;

@Service
@Transactional
public class UpdateShiftUseCase {

	private final GetAssignmentUseCase getAssignment;
	private final ShiftRules rules;
	private final ShiftRepository shifts;
	private final ShiftMapper shiftMapper;

	public UpdateShiftUseCase(GetAssignmentUseCase getAssignment, ShiftRules rules, ShiftRepository shifts,
			ShiftMapper shiftMapper) {
		this.getAssignment = getAssignment;
		this.rules = rules;
		this.shifts = shifts;
		this.shiftMapper = shiftMapper;
	}

	public Shift update(UUID id, long version, DayOfWeek day, LocalTime startTime, LocalTime endTime) {
		var existing = shifts.findById(id).orElseThrow(() -> new ShiftNotFoundException(id));
		var assignment = getAssignment.get(existing.assignmentId());
		var updated = shiftMapper.toUpdated(existing, day, startTime, endTime, version);
		rules.check(assignment, updated);
		return shifts.save(updated);
	}

}
