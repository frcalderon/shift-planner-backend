package com.frcalderon.shiftplanner.week.domain;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.PlannedHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public record WeekOverview(UUID storeId, IsoWeek week, EffectiveSchedule schedule,
		List<AssignmentOverview> assignments, Totals totals, Optional<WeekClosure> closure) {

	private static final int DAYS_IN_WEEK = 7;

	public record AssignmentOverview(WeeklyAssignment assignment, String employeeName, List<Shift> shifts,
			AssignmentHours hours, int daysWorked, int daysOff) {
	}

	public record DayTotal(DayOfWeek day, BigDecimal plannedHours) {
	}

	public record Totals(List<DayTotal> days, BigDecimal plannedHours, BigDecimal contractedHours,
			BigDecimal difference) {
	}

	public static WeekOverview of(UUID storeId, EffectiveSchedule schedule, List<WeekPlanEntry> plan,
			Optional<WeekClosure> closure) {
		var assignments = plan.stream().map(WeekOverview::toOverview).toList();
		var allShifts = plan.stream().flatMap(entry -> entry.shifts().stream()).toList();
		Map<DayOfWeek, List<Shift>> byDay = allShifts.stream().collect(Collectors.groupingBy(Shift::day));
		var days = Arrays.stream(DayOfWeek.values())
				.map(day -> new DayTotal(day, PlannedHours.of(byDay.getOrDefault(day, List.of())))).toList();
		var planned = PlannedHours.of(allShifts);
		var contracted = plan.stream().map(entry -> entry.hours().contractedHours()).reduce(BigDecimal.ZERO,
				BigDecimal::add).setScale(2);
		return new WeekOverview(storeId, schedule.week(), schedule, assignments,
				new Totals(days, planned, contracted, planned.subtract(contracted)), closure);
	}

	private static AssignmentOverview toOverview(WeekPlanEntry entry) {
		long daysWorked = entry.shifts().stream().map(Shift::day).distinct().count();
		return new AssignmentOverview(entry.assignment(), entry.employeeName(), entry.shifts(), entry.hours(),
				(int) daysWorked, DAYS_IN_WEEK - (int) daysWorked);
	}

}
