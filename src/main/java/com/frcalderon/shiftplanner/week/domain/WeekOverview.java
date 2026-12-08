package com.frcalderon.shiftplanner.week.domain;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.PlannedHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public record WeekOverview(UUID storeId, IsoWeek week, EffectiveSchedule schedule,
		List<AssignmentOverview> assignments, Totals totals, Optional<WeekClosure> closure,
		Optional<WeekPublication> publication, boolean changedSincePublication,
		List<RemovedEmployee> removedEmployees) {

	private static final int DAYS_IN_WEEK = 7;

	public record AssignmentOverview(WeeklyAssignment assignment, String employeeName, List<Shift> shifts,
			AssignmentHours hours, int daysWorked, int daysOff, boolean changedSincePublication) {
	}

	public record RemovedEmployee(UUID employeeId, String employeeName) {
	}

	public record DayTotal(DayOfWeek day, BigDecimal plannedHours) {
	}

	public record Totals(List<DayTotal> days, BigDecimal plannedHours, BigDecimal contractedHours,
			BigDecimal difference) {
	}

	public static WeekOverview of(UUID storeId, EffectiveSchedule schedule, List<WeekPlanEntry> plan,
			Optional<WeekClosure> closure, Optional<WeekPublication> publication,
			Function<List<UUID>, Map<UUID, String>> namesOf) {
		var diff = PublicationDiff.of(publication, plan);
		var changed = diff.changes().stream().filter(change -> change.entry() != null).collect(
				Collectors.toMap(change -> change.entry().assignment().id(),
						change -> publication.isPresent() && (change.status() == PublicationDiff.Status.NEW
								|| change.status() == PublicationDiff.Status.UPDATED)));
		var assignments = plan.stream().map(entry -> toOverview(entry, changed.get(entry.assignment().id()))).toList();
		var removedIds = diff.changes().stream().filter(change -> change.status() == PublicationDiff.Status.REMOVED)
				.map(PublicationDiff.Change::employeeId).toList();
		var names = removedIds.isEmpty() ? Map.<UUID, String>of() : namesOf.apply(removedIds);
		var removed = removedIds.stream().map(id -> new RemovedEmployee(id, names.get(id))).toList();
		var anyChange = publication.isPresent() && !diff.notified().isEmpty();
		var allShifts = plan.stream().flatMap(entry -> entry.shifts().stream()).toList();
		Map<DayOfWeek, List<Shift>> byDay = allShifts.stream().collect(Collectors.groupingBy(Shift::day));
		var days = Arrays.stream(DayOfWeek.values())
				.map(day -> new DayTotal(day, PlannedHours.of(byDay.getOrDefault(day, List.of())))).toList();
		var planned = PlannedHours.of(allShifts);
		var contracted = plan.stream().map(entry -> entry.hours().contractedHours()).reduce(BigDecimal.ZERO,
				BigDecimal::add).setScale(2);
		return new WeekOverview(storeId, schedule.week(), schedule, assignments,
				new Totals(days, planned, contracted, planned.subtract(contracted)), closure, publication,
				anyChange, removed);
	}

	private static AssignmentOverview toOverview(WeekPlanEntry entry, boolean changed) {
		long daysWorked = entry.shifts().stream().map(Shift::day).distinct().count();
		return new AssignmentOverview(entry.assignment(), entry.employeeName(), entry.shifts(), entry.hours(),
				(int) daysWorked, DAYS_IN_WEEK - (int) daysWorked, changed);
	}

}
