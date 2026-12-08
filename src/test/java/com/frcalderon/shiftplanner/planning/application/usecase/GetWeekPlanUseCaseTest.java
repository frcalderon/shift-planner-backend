package com.frcalderon.shiftplanner.planning.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;
import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@ExtendWith(MockitoExtension.class)
class GetWeekPlanUseCaseTest {

	@Mock
	private StoreAccessGuard guard;

	@Mock
	private ListEmployeesByIdUseCase listEmployees;

	@Mock
	private WeeklyAssignmentRepository assignments;

	@Mock
	private ShiftRepository shifts;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	private GetWeekPlanUseCase useCase() {
		return new GetWeekPlanUseCase(listEmployees, assignments, shifts, guard);
	}

	private Employee employee(String name) {
		return new Employee(UUID.randomUUID(), name, name + "@example.com", BigDecimal.TEN, BigDecimal.ZERO, null);
	}

	private WeeklyAssignment assignment(Employee employee, String contracted) {
		return new WeeklyAssignment(UUID.randomUUID(), storeId, employee.id(), week, new BigDecimal(contracted), null);
	}

	private Shift shift(WeeklyAssignment assignment, DayOfWeek day, String start, String end) {
		return new Shift(UUID.randomUUID(), assignment.id(), day, LocalTime.parse(start), LocalTime.parse(end), null);
	}

	@Test
	void joinsNamesShiftsAndHoursWithOneCallPerSourceAndSortsByNameThenId() {
		var zoe = employee("Zoe");
		var ana = employee("Ana");
		var zoeAssignment = assignment(zoe, "10");
		var anaAssignment = assignment(ana, "8");
		var anaMonday = shift(anaAssignment, DayOfWeek.MONDAY, "09:00", "13:00");
		var anaEvening = shift(anaAssignment, DayOfWeek.MONDAY, "17:00", "21:00");
		var zoeTuesday = shift(zoeAssignment, DayOfWeek.TUESDAY, "09:45", "10:00");
		given(assignments.findByStoreAndWeek(storeId, week)).willReturn(List.of(zoeAssignment, anaAssignment));
		given(listEmployees.list(List.of(zoe.id(), ana.id()))).willReturn(List.of(zoe, ana));
		given(shifts.findByAssignmentIds(List.of(zoeAssignment.id(), anaAssignment.id())))
				.willReturn(List.of(zoeTuesday, anaMonday, anaEvening));

		var plan = useCase().get(storeId, week);

		assertThat(plan).extracting(WeekPlanEntry::employeeName).containsExactly("Ana", "Zoe");
		assertThat(plan.get(0).shifts()).containsExactly(anaMonday, anaEvening);
		assertThat(plan.get(0).hours().plannedHours()).isEqualTo(new BigDecimal("8.00"));
		assertThat(plan.get(0).hours().difference()).isEqualTo(new BigDecimal("0.00"));
		assertThat(plan.get(1).shifts()).containsExactly(zoeTuesday);
		assertThat(plan.get(1).hours().plannedHours()).isEqualTo(new BigDecimal("0.25"));
		verify(listEmployees).list(List.of(zoe.id(), ana.id()));
		verify(shifts).findByAssignmentIds(List.of(zoeAssignment.id(), anaAssignment.id()));
		verifyNoMoreInteractions(listEmployees, shifts);
	}

	@Test
	void assignmentWithoutShiftsGetsZeroPlannedHoursWithScaleTwo() {
		var ana = employee("Ana");
		var anaAssignment = assignment(ana, "30");
		given(assignments.findByStoreAndWeek(storeId, week)).willReturn(List.of(anaAssignment));
		given(listEmployees.list(List.of(ana.id()))).willReturn(List.of(ana));
		given(shifts.findByAssignmentIds(List.of(anaAssignment.id()))).willReturn(List.of());

		var entry = useCase().get(storeId, week).getFirst();

		assertThat(entry.shifts()).isEmpty();
		assertThat(entry.hours().plannedHours()).isEqualTo(new BigDecimal("0.00"));
		assertThat(entry.hours().difference()).isEqualTo(new BigDecimal("-30.00"));
	}

	@Test
	void emptyWeekDoesNotQueryEmployeesNorShifts() {
		given(assignments.findByStoreAndWeek(storeId, week)).willReturn(List.of());

		assertThat(useCase().get(storeId, week)).isEmpty();
		verifyNoInteractions(listEmployees, shifts);
	}

}
