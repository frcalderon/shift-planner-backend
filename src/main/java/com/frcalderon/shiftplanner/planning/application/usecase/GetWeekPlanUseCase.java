package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.PlannedHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;

/**
 * Batch entry point for other contexts (week overview, week closure): three queries however many assignments there
 * are. It does not check that the store exists, the caller must have done it.
 */
@Service
@Transactional(readOnly = true)
public class GetWeekPlanUseCase {

	private final ListEmployeesByIdUseCase listEmployees;
	private final WeeklyAssignmentRepository assignments;
	private final ShiftRepository shifts;
	private final StoreAccessGuard guard;

	public GetWeekPlanUseCase(ListEmployeesByIdUseCase listEmployees, WeeklyAssignmentRepository assignments,
			ShiftRepository shifts, StoreAccessGuard guard) {
		this.guard = guard;
		this.listEmployees = listEmployees;
		this.assignments = assignments;
		this.shifts = shifts;
	}

	public List<WeekPlanEntry> get(UUID storeId, IsoWeek week) {
		guard.ensureCanAccess(storeId);
		var found = assignments.findByStoreAndWeek(storeId, week);
		if (found.isEmpty()) {
			return List.of();
		}
		Map<UUID, String> names = listEmployees.list(found.stream().map(WeeklyAssignment::employeeId).distinct().toList())
				.stream().collect(Collectors.toMap(Employee::id, Employee::name));
		Map<UUID, List<Shift>> shiftsByAssignment = new HashMap<>();
		for (Shift shift : shifts.findByAssignmentIds(found.stream().map(WeeklyAssignment::id).toList())) {
			shiftsByAssignment.computeIfAbsent(shift.assignmentId(), id -> new ArrayList<>()).add(shift);
		}
		return found.stream().map(assignment -> {
			var assignmentShifts = shiftsByAssignment.getOrDefault(assignment.id(), List.of());
			return new WeekPlanEntry(assignment, names.get(assignment.employeeId()), assignmentShifts,
					new AssignmentHours(assignment.contractedHours(), PlannedHours.of(assignmentShifts)));
		}).sorted(Comparator.comparing(WeekPlanEntry::employeeName).thenComparing(entry -> entry.assignment().id()))
				.toList();
	}

}
