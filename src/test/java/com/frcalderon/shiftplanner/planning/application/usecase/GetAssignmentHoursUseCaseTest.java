package com.frcalderon.shiftplanner.planning.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@ExtendWith(MockitoExtension.class)
class GetAssignmentHoursUseCaseTest {

	@Mock
	private GetAssignmentUseCase getAssignment;

	@Mock
	private ShiftRepository shifts;

	private final WeeklyAssignment assignment = new WeeklyAssignment(UUID.randomUUID(), UUID.randomUUID(),
			UUID.randomUUID(), new IsoWeek(2026, 43), new BigDecimal("30"), null);

	private Shift shift(int startHour, int endHour) {
		return new Shift(UUID.randomUUID(), assignment.id(), DayOfWeek.MONDAY, LocalTime.of(startHour, 0),
				LocalTime.of(endHour, 0), null);
	}

	@Test
	void sumsTheShiftsAndKeepsTheContractedHours() {
		given(getAssignment.get(assignment.id())).willReturn(assignment);
		given(shifts.findByAssignmentId(assignment.id())).willReturn(List.of(shift(9, 13), shift(17, 21)));

		var hours = new GetAssignmentHoursUseCase(getAssignment, shifts).get(assignment.id());

		assertThat(hours).isEqualTo(new AssignmentHours(new BigDecimal("30.00"), new BigDecimal("8.00")));
		assertThat(hours.difference()).isEqualTo(new BigDecimal("-22.00"));
	}

	@Test
	void assignmentWithoutShiftsHasZeroPlannedHours() {
		given(getAssignment.get(assignment.id())).willReturn(assignment);
		given(shifts.findByAssignmentId(assignment.id())).willReturn(List.of());

		assertThat(new GetAssignmentHoursUseCase(getAssignment, shifts).get(assignment.id()).plannedHours())
				.isEqualTo(new BigDecimal("0.00"));
	}

	@Test
	void unknownAssignmentIsReported() {
		given(getAssignment.get(assignment.id())).willThrow(new AssignmentNotFoundException(assignment.id()));

		assertThatThrownBy(() -> new GetAssignmentHoursUseCase(getAssignment, shifts).get(assignment.id()))
				.isInstanceOf(AssignmentNotFoundException.class);
		verifyNoInteractions(shifts);
	}

}
