package com.frcalderon.shiftplanner.planning.application.usecase;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.rule.ShiftRules;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;

@Service
@Transactional
public class CreateShiftUseCase {

	private final GetAssignmentUseCase getAssignment;
	private final ShiftRules rules;
	private final ShiftRepository shifts;

	public CreateShiftUseCase(GetAssignmentUseCase getAssignment, ShiftRules rules, ShiftRepository shifts) {
		this.getAssignment = getAssignment;
		this.rules = rules;
		this.shifts = shifts;
	}

	public Shift create(UUID assignmentId, DayOfWeek day, LocalTime startTime, LocalTime endTime) {
		var shift = new Shift(null, assignmentId, day, startTime, endTime, null);
		rules.check(getAssignment.get(assignmentId), shift);
		return shifts.save(shift);
	}

}
