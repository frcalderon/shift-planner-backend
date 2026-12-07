package com.frcalderon.shiftplanner.planning.application.rule;

import java.util.Objects;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftOutsideStoreHoursException;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftOverlapException;
import com.frcalderon.shiftplanner.planning.domain.exception.StoreClosedException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.schedule.application.service.StoreScheduleResolver;

@Component
public class ShiftRules {

	private final StoreScheduleResolver schedules;
	private final ShiftRepository shifts;
	private final WeeklyAssignmentRepository assignments;

	public ShiftRules(StoreScheduleResolver schedules, ShiftRepository shifts,
			WeeklyAssignmentRepository assignments) {
		this.schedules = schedules;
		this.shifts = shifts;
		this.assignments = assignments;
	}

	public void check(WeeklyAssignment assignment, Shift candidate) {
		checkWithinStoreHours(assignment, candidate);
		checkNoOverlap(assignment, candidate);
		// TODO(#22): semana bloqueada
	}

	private void checkWithinStoreHours(WeeklyAssignment assignment, Shift candidate) {
		var hours = schedules.resolve(assignment.storeId(), assignment.week()).hours().forDay(candidate.day());
		if (hours.closed()) {
			throw new StoreClosedException(candidate.day());
		}
		if (!hours.contains(candidate.startTime(), candidate.endTime())) {
			throw new ShiftOutsideStoreHoursException(candidate.day(), hours.opensAt(), hours.closesAt());
		}
	}

	private void checkNoOverlap(WeeklyAssignment assignment, Shift candidate) {
		assignments.lockByEmployeeAndWeek(assignment.employeeId(), assignment.week());
		shifts.findByEmployeeAndWeek(assignment.employeeId(), assignment.week()).stream()
				.filter(other -> !Objects.equals(other.id(), candidate.id()))
				.filter(candidate::overlaps)
				.findFirst()
				.ifPresent(other -> {
					throw new ShiftOverlapException(other.id());
				});
	}

}
