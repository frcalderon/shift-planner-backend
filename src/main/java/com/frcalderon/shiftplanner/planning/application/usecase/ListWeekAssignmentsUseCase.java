package com.frcalderon.shiftplanner.planning.application.usecase;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional(readOnly = true)
public class ListWeekAssignmentsUseCase {

	public record Item(WeeklyAssignment assignment, String employeeName) {
	}

	private final GetStoreUseCase getStore;
	private final ListEmployeesByIdUseCase listEmployees;
	private final WeeklyAssignmentRepository assignments;

	public ListWeekAssignmentsUseCase(GetStoreUseCase getStore, ListEmployeesByIdUseCase listEmployees,
			WeeklyAssignmentRepository assignments) {
		this.getStore = getStore;
		this.listEmployees = listEmployees;
		this.assignments = assignments;
	}

	public List<Item> list(UUID storeId, IsoWeek week) {
		getStore.get(storeId);
		var found = assignments.findByStoreAndWeek(storeId, week);
		Map<UUID, String> names = listEmployees.list(found.stream().map(WeeklyAssignment::employeeId).distinct().toList())
				.stream().collect(Collectors.toMap(Employee::id, Employee::name));
		return found.stream()
				.map(assignment -> new Item(assignment, names.get(assignment.employeeId())))
				.sorted(Comparator.comparing(Item::employeeName).thenComparing(item -> item.assignment().id()))
				.toList();
	}

}
