package com.frcalderon.shiftplanner.planning.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.planning.application.mapper.ShiftMapperImpl;
import com.frcalderon.shiftplanner.planning.application.rule.ShiftRules;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.exception.InvalidShiftException;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;

@ExtendWith(MockitoExtension.class)
class ShiftUseCasesTest {

	@Mock
	private GetAssignmentUseCase getAssignment;

	@Mock
	private ShiftRules rules;

	@Mock
	private ShiftRepository shifts;

	@Mock
	private WeekLockGuard weekLock;

	private final Instant now = Instant.parse("2026-10-19T10:00:00Z");
	private final WeeklyAssignment assignment = new WeeklyAssignment(UUID.randomUUID(), UUID.randomUUID(),
			UUID.randomUUID(), new IsoWeek(2026, 43), BigDecimal.TEN, null);
	private final Shift existing = new Shift(UUID.randomUUID(), assignment.id(), DayOfWeek.MONDAY,
			LocalTime.of(9, 0), LocalTime.of(13, 0), new Audit(now, "system", now, "system", 2L));

	@Test
	void createChecksTheRulesWithTheCandidateAndSaves() {
		given(getAssignment.get(assignment.id())).willReturn(assignment);
		given(shifts.save(any())).willAnswer(i -> i.getArgument(0));
		var candidate = new Shift(null, assignment.id(), DayOfWeek.TUESDAY, LocalTime.of(9, 0), LocalTime.of(13, 0),
				null);

		var created = new CreateShiftUseCase(getAssignment, rules, shifts).create(assignment.id(),
				DayOfWeek.TUESDAY, LocalTime.of(9, 0), LocalTime.of(13, 0));

		assertThat(created).isEqualTo(candidate);
		var order = inOrder(rules, shifts);
		order.verify(rules).check(assignment, candidate);
		order.verify(shifts).save(candidate);
	}

	@Test
	void createRejectsInvalidShiftsBeforeAnyLookup() {
		assertThatThrownBy(() -> new CreateShiftUseCase(getAssignment, rules, shifts).create(assignment.id(),
				DayOfWeek.TUESDAY, LocalTime.of(13, 0), LocalTime.of(9, 0))).isInstanceOf(InvalidShiftException.class);
		verifyNoInteractions(getAssignment, rules, shifts);
	}

	@Test
	void createWithUnknownAssignmentIsReported() {
		given(getAssignment.get(assignment.id())).willThrow(new AssignmentNotFoundException(assignment.id()));

		assertThatThrownBy(() -> new CreateShiftUseCase(getAssignment, rules, shifts).create(assignment.id(),
				DayOfWeek.TUESDAY, LocalTime.of(9, 0), LocalTime.of(13, 0)))
				.isInstanceOf(AssignmentNotFoundException.class);
		verify(shifts, never()).save(any());
	}

	@Test
	void listChecksTheAssignmentAndReturnsItsShifts() {
		given(getAssignment.get(assignment.id())).willReturn(assignment);
		given(shifts.findByAssignmentId(assignment.id())).willReturn(List.of(existing));

		assertThat(new ListAssignmentShiftsUseCase(getAssignment, shifts).list(assignment.id()))
				.containsExactly(existing);
	}

	@Test
	void listWithUnknownAssignmentIsReported() {
		given(getAssignment.get(assignment.id())).willThrow(new AssignmentNotFoundException(assignment.id()));

		assertThatThrownBy(() -> new ListAssignmentShiftsUseCase(getAssignment, shifts).list(assignment.id()))
				.isInstanceOf(AssignmentNotFoundException.class);
	}

	@Test
	void getReturnsOrThrows() {
		given(shifts.findById(existing.id())).willReturn(Optional.of(existing));
		var missing = UUID.randomUUID();
		given(shifts.findById(missing)).willReturn(Optional.empty());

		assertThat(new GetShiftUseCase(shifts, getAssignment).get(existing.id())).isEqualTo(existing);
		assertThatThrownBy(() -> new GetShiftUseCase(shifts, getAssignment).get(missing)).isInstanceOf(ShiftNotFoundException.class);
	}

	@Test
	void updateKeepsTheAssignmentAppliesTheClientVersionAndChecksTheRules() {
		given(shifts.findById(existing.id())).willReturn(Optional.of(existing));
		given(getAssignment.get(assignment.id())).willReturn(assignment);
		given(shifts.save(any())).willAnswer(i -> i.getArgument(0));
		var expected = new Shift(existing.id(), assignment.id(), DayOfWeek.FRIDAY, LocalTime.of(10, 0),
				LocalTime.of(15, 30), new Audit(now, "system", now, "system", 5L));

		var updated = new UpdateShiftUseCase(getAssignment, rules, shifts, new ShiftMapperImpl()).update(
				existing.id(), 5, DayOfWeek.FRIDAY, LocalTime.of(10, 0), LocalTime.of(15, 30));

		assertThat(updated).isEqualTo(expected);
		verify(rules).check(assignment, expected);
		verify(shifts).save(expected);
	}

	@Test
	void updateRejectsInvalidValuesAndMissingShifts() {
		given(shifts.findById(existing.id())).willReturn(Optional.of(existing));
		var missing = UUID.randomUUID();
		given(shifts.findById(missing)).willReturn(Optional.empty());
		var useCase = new UpdateShiftUseCase(getAssignment, rules, shifts, new ShiftMapperImpl());

		assertThatThrownBy(() -> useCase.update(existing.id(), 2, DayOfWeek.FRIDAY, LocalTime.of(9, 7),
				LocalTime.of(15, 0))).isInstanceOf(InvalidShiftException.class);
		assertThatThrownBy(() -> useCase.update(missing, 0, DayOfWeek.FRIDAY, LocalTime.of(9, 0),
				LocalTime.of(15, 0))).isInstanceOf(ShiftNotFoundException.class);
		verify(shifts, never()).save(any());
		verifyNoInteractions(rules);
	}

	@Test
	void deleteUsesTheClientVersion() {
		given(shifts.findById(existing.id())).willReturn(Optional.of(existing));
		given(getAssignment.get(assignment.id())).willReturn(assignment);

		deleteUseCase().delete(existing.id(), 7);

		var order = org.mockito.Mockito.inOrder(weekLock, shifts);
		order.verify(weekLock).ensureOpen(assignment.storeId(), assignment.week());
		order.verify(shifts).delete(any());

		verify(shifts).delete(new Shift(existing.id(), assignment.id(), DayOfWeek.MONDAY, LocalTime.of(9, 0),
				LocalTime.of(13, 0), new Audit(now, "system", now, "system", 7L)));
	}

	private DeleteShiftUseCase deleteUseCase() {
		return new DeleteShiftUseCase(shifts, new ShiftMapperImpl(), getAssignment, weekLock);
	}

	@Test
	void deleteOfAShiftInAClosedWeekIsRejected() {
		given(shifts.findById(existing.id())).willReturn(Optional.of(existing));
		given(getAssignment.get(assignment.id())).willReturn(assignment);
		doThrow(new WeekClosedException(assignment.storeId(), assignment.week())).when(weekLock)
				.ensureOpen(assignment.storeId(), assignment.week());

		assertThatThrownBy(() -> deleteUseCase().delete(existing.id(), 7)).isInstanceOf(WeekClosedException.class);
		verify(shifts, never()).delete(any());
	}

	@Test
	void deleteOfAMissingShiftIsReported() {
		var missing = UUID.randomUUID();
		given(shifts.findById(missing)).willReturn(Optional.empty());

		assertThatThrownBy(() -> deleteUseCase().delete(missing, 0))
				.isInstanceOf(ShiftNotFoundException.class);
		verify(shifts, never()).delete(any());
	}

}
