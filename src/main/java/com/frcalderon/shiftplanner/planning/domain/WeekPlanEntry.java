package com.frcalderon.shiftplanner.planning.domain;

import java.util.List;

public record WeekPlanEntry(WeeklyAssignment assignment, String employeeName, List<Shift> shifts,
		AssignmentHours hours) {

	public WeekPlanEntry {
		shifts = List.copyOf(shifts);
	}

}
