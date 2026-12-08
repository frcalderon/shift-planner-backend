package com.frcalderon.shiftplanner.week.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;

public record PublishedEmployee(UUID employeeId, BigDecimal contractedHours, List<PublishedShift> shifts) {

	public PublishedEmployee {
		Objects.requireNonNull(employeeId, "employeeId");
		Objects.requireNonNull(contractedHours, "contractedHours");
		contractedHours = contractedHours.setScale(2);
		shifts = shifts.stream().sorted(PublishedShift.ORDER).toList();
	}

	public static PublishedEmployee from(WeekPlanEntry entry) {
		return new PublishedEmployee(entry.assignment().employeeId(), entry.assignment().contractedHours(),
				entry.shifts().stream().map(shift -> new PublishedShift(shift.day(), shift.startTime(), shift.endTime()))
						.toList());
	}

	public boolean sameContentAs(PublishedEmployee other) {
		return contractedHours.compareTo(other.contractedHours) == 0 && shifts.equals(other.shifts);
	}

}
