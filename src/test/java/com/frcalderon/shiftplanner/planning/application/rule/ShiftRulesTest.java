package com.frcalderon.shiftplanner.planning.application.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftOverlapException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@ExtendWith(MockitoExtension.class)
class ShiftRulesTest {

	@Mock
	private ShiftRepository shifts;

	@Mock
	private WeeklyAssignmentRepository assignments;

	private final IsoWeek week = new IsoWeek(2026, 43);
	private final WeeklyAssignment assignment = new WeeklyAssignment(UUID.randomUUID(), UUID.randomUUID(),
			UUID.randomUUID(), week, BigDecimal.TEN, null);

	private ShiftRules rules() {
		return new ShiftRules(shifts, assignments);
	}

	private Shift shift(UUID id, UUID assignmentId, DayOfWeek day, int startHour, int endHour) {
		return new Shift(id, assignmentId, day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0), null);
	}

	private Shift candidate(DayOfWeek day, int startHour, int endHour) {
		return shift(null, assignment.id(), day, startHour, endHour);
	}

	private Shift existing(DayOfWeek day, int startHour, int endHour) {
		return shift(UUID.randomUUID(), UUID.randomUUID(), day, startHour, endHour);
	}

	@Test
	void locksTheEmployeeWeekBeforeQueryingTheirShifts() {
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of());

		rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14));

		var order = inOrder(assignments, shifts);
		order.verify(assignments).lockByEmployeeAndWeek(assignment.employeeId(), week);
		order.verify(shifts).findByEmployeeAndWeek(assignment.employeeId(), week);
	}

	@Test
	void partialOverlapIsRejectedWithTheConflictingShiftId() {
		var other = existing(DayOfWeek.MONDAY, 12, 16);
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of(other));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOfSatisfying(ShiftOverlapException.class, ex -> {
					assertThat(ex.code()).isEqualTo("SHIFT_OVERLAP");
					assertThat(ex.properties()).containsEntry("conflictingShiftId", other.id());
				});
	}

	@Test
	void containedAndContainingShiftsOverlap() {
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week))
				.willReturn(List.of(existing(DayOfWeek.MONDAY, 8, 20)));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOf(ShiftOverlapException.class);
	}

	@Test
	void shiftsThatOnlyTouchAtTheEdgesDoNotOverlap() {
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week))
				.willReturn(List.of(existing(DayOfWeek.MONDAY, 6, 10), existing(DayOfWeek.MONDAY, 14, 18)));

		assertThatCode(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14))).doesNotThrowAnyException();
	}

	@Test
	void shiftsOnAnotherDayDoNotOverlap() {
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week))
				.willReturn(List.of(existing(DayOfWeek.TUESDAY, 10, 14)));

		assertThatCode(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14))).doesNotThrowAnyException();
	}

	@Test
	void onlyTheShiftsOfTheEmployeeAreQueried() {
		var otherEmployee = UUID.randomUUID();
		given(shifts.findByEmployeeAndWeek(otherEmployee, week)).willReturn(List.of());

		var other = new WeeklyAssignment(UUID.randomUUID(), assignment.storeId(), otherEmployee, week, BigDecimal.TEN,
				null);
		assertThatCode(() -> rules().check(other, shift(null, other.id(), DayOfWeek.MONDAY, 10, 14)))
				.doesNotThrowAnyException();
	}

	@Test
	void anotherStoreOfTheSameEmployeeCounts() {
		var elsewhere = existing(DayOfWeek.MONDAY, 13, 17);
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of(elsewhere));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOfSatisfying(ShiftOverlapException.class,
						ex -> assertThat(ex.properties()).containsEntry("conflictingShiftId", elsewhere.id()));
	}

	@Test
	void updatingAShiftIgnoresItself() {
		var self = shift(UUID.randomUUID(), assignment.id(), DayOfWeek.MONDAY, 10, 14);
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of(self));

		assertThatCode(() -> rules().check(assignment, shift(self.id(), assignment.id(), DayOfWeek.MONDAY, 11, 15)))
				.doesNotThrowAnyException();
	}

	@Test
	void updatingAShiftStillConflictsWithOthers() {
		var self = shift(UUID.randomUUID(), assignment.id(), DayOfWeek.MONDAY, 10, 14);
		var other = existing(DayOfWeek.MONDAY, 15, 18);
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of(self, other));

		assertThatThrownBy(() -> rules().check(assignment, shift(self.id(), assignment.id(), DayOfWeek.MONDAY, 11, 16)))
				.isInstanceOfSatisfying(ShiftOverlapException.class,
						ex -> assertThat(ex.properties()).containsEntry("conflictingShiftId", other.id()));
	}

	@Test
	void reportsTheFirstConflictInTheOrderReturnedByTheRepository() {
		var first = existing(DayOfWeek.MONDAY, 9, 11);
		var second = existing(DayOfWeek.MONDAY, 12, 15);
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of(first, second));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOfSatisfying(ShiftOverlapException.class,
						ex -> assertThat(ex.properties()).containsEntry("conflictingShiftId", first.id()));
	}

}
