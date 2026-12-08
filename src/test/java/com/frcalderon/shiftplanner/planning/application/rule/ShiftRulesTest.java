package com.frcalderon.shiftplanner.planning.application.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftOutsideStoreHoursException;
import com.frcalderon.shiftplanner.planning.domain.exception.ShiftOverlapException;
import com.frcalderon.shiftplanner.planning.domain.exception.StoreClosedException;
import com.frcalderon.shiftplanner.planning.domain.repository.ShiftRepository;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.schedule.application.service.StoreScheduleResolver;
import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule.Source;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;

@ExtendWith(MockitoExtension.class)
class ShiftRulesTest {

	@Mock
	private StoreScheduleResolver schedules;

	@Mock
	private ShiftRepository shifts;

	@Mock
	private WeeklyAssignmentRepository assignments;

	@Mock
	private WeekLockGuard weekLock;

	@Mock
	private StoreAccessGuard storeAccess;

	@Mock
	private GetStoreUseCase getStore;

	private final UUID otherStoreId = UUID.randomUUID();
	private final java.util.Map<UUID, UUID> storeByAssignment = new java.util.HashMap<>();

	private final IsoWeek week = new IsoWeek(2026, 43);
	private final WeeklyAssignment assignment = new WeeklyAssignment(UUID.randomUUID(), UUID.randomUUID(),
			UUID.randomUUID(), week, BigDecimal.TEN, null);

	@BeforeEach
	void storeIsOpenAllDay() {
		givenSchedule(Source.DEFAULT, null);
		lenient().when(assignments.findById(any())).thenAnswer(call -> {
			UUID id = call.getArgument(0);
			return java.util.Optional.ofNullable(storeByAssignment.get(id)).map(storeId -> new WeeklyAssignment(id,
					storeId, assignment.employeeId(), week, BigDecimal.TEN, null));
		});
		lenient().when(storeAccess.canAccess(any())).thenReturn(true);
		lenient().when(getStore.get(otherStoreId)).thenReturn(new Store(otherStoreId, "Centro", null, null));
		lenient().when(getStore.get(assignment.storeId()))
				.thenReturn(new Store(assignment.storeId(), "Norte", null, null));
	}

	private void givenSchedule(Source source, DayHours monday) {
		var days = new ArrayList<DayHours>();
		for (var day : DayOfWeek.values()) {
			days.add(day == DayOfWeek.MONDAY && monday != null ? monday
					: DayHours.open(day, LocalTime.MIDNIGHT, LocalTime.of(23, 45)));
		}
		lenient().when(schedules.resolve(assignment.storeId(), week))
				.thenReturn(new EffectiveSchedule(week, source, new WeeklyHours(days)));
	}

	private ShiftRules rules() {
		return new ShiftRules(schedules, shifts, assignments, weekLock, storeAccess, getStore);
	}

	private Shift shift(UUID id, UUID assignmentId, DayOfWeek day, int startHour, int endHour) {
		return new Shift(id, assignmentId, day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0), null);
	}

	private Shift candidate(DayOfWeek day, int startHour, int endHour) {
		return shift(null, assignment.id(), day, startHour, endHour);
	}

	private Shift existing(DayOfWeek day, int startHour, int endHour) {
		var other = shift(UUID.randomUUID(), UUID.randomUUID(), day, startHour, endHour);
		givenAssignmentInStore(other, otherStoreId);
		return other;
	}

	private void givenAssignmentInStore(Shift shift, UUID storeId) {
		storeByAssignment.put(shift.assignmentId(), storeId);
	}

	@Test
	void closedWeekIsRejectedBeforeAnyOtherRule() {
		doThrow(new WeekClosedException(assignment.storeId(), week)).when(weekLock).ensureOpen(assignment.storeId(), week);
		givenSchedule(Source.OVERRIDE, DayHours.closed(DayOfWeek.MONDAY));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOfSatisfying(WeekClosedException.class, ex -> {
					assertThat(ex.code()).isEqualTo("WEEK_CLOSED");
					assertThat(ex.properties()).containsEntry("storeId", assignment.storeId())
							.containsEntry("year", 2026).containsEntry("week", 43);
				});
		verifyNoInteractions(schedules, assignments, shifts);
	}

	@Test
	void theWeekLockIsTakenBeforeReadingTheScheduleAndTheOverlaps() {
		rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14));

		var order = inOrder(weekLock, schedules, assignments);
		order.verify(weekLock).ensureOpen(assignment.storeId(), week);
		order.verify(schedules).resolve(assignment.storeId(), week);
		order.verify(assignments).lockByEmployeeAndWeek(assignment.employeeId(), week);
	}

	@Test
	void closedDayIsRejectedWithTheDayAndNoLock() {
		givenSchedule(Source.OVERRIDE, DayHours.closed(DayOfWeek.MONDAY));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOfSatisfying(StoreClosedException.class, ex -> {
					assertThat(ex.code()).isEqualTo("STORE_CLOSED");
					assertThat(ex.properties()).containsEntry("dayOfWeek", 1);
				});
		verifyNoInteractions(assignments, shifts);
	}

	@Test
	void shiftOutsideTheHoursIsRejectedForOverrideAndDefaultSchedules() {
		for (var source : Source.values()) {
			givenSchedule(source, DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(21, 0)));

			for (var shift : List.of(candidate(DayOfWeek.MONDAY, 8, 12), candidate(DayOfWeek.MONDAY, 18, 22))) {
				assertThatThrownBy(() -> rules().check(assignment, shift))
						.isInstanceOfSatisfying(ShiftOutsideStoreHoursException.class, ex -> {
							assertThat(ex.code()).isEqualTo("SHIFT_OUTSIDE_STORE_HOURS");
							assertThat(ex.properties()).containsEntry("dayOfWeek", 1)
									.containsEntry("opensAt", "09:00").containsEntry("closesAt", "21:00");
						});
			}
		}
		verifyNoInteractions(assignments, shifts);
	}

	@Test
	void shiftsExactlyOnTheOpeningAndClosingTimesAreAllowed() {
		givenSchedule(Source.DEFAULT, DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(21, 0)));
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of());

		assertThatCode(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 9, 21))).doesNotThrowAnyException();
	}

	@Test
	void storeHoursAreCheckedBeforeOverlap() {
		givenSchedule(Source.DEFAULT, DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(21, 0)));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 7, 10)))
				.isInstanceOf(ShiftOutsideStoreHoursException.class);
		verifyNoInteractions(shifts);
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

	@Test
	void overlapInAnAccessibleStoreReportsTheStoreDayAndTimes() {
		var other = existing(DayOfWeek.MONDAY, 12, 16);
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of(other));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOfSatisfying(ShiftOverlapException.class, ex -> assertThat(ex.properties())
						.containsEntry("conflictingShiftId", other.id())
						.containsEntry("conflictingStoreId", otherStoreId)
						.containsEntry("conflictingStoreName", "Centro")
						.containsEntry("conflictingDayOfWeek", 1)
						.containsEntry("conflictingStartTime", "12:00")
						.containsEntry("conflictingEndTime", "16:00")
						.containsEntry("conflictingStoreHidden", false));
	}

	@Test
	void overlapInTheSameStoreReportsThatStore() {
		var other = shift(UUID.randomUUID(), UUID.randomUUID(), DayOfWeek.MONDAY, 12, 16);
		givenAssignmentInStore(other, assignment.storeId());
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of(other));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOfSatisfying(ShiftOverlapException.class, ex -> assertThat(ex.properties())
						.containsEntry("conflictingStoreId", assignment.storeId())
						.containsEntry("conflictingStoreName", "Norte"));
	}

	@Test
	void overlapInAStoreTheUserCannotAccessOmitsTheStoreAndSetsTheFlag() {
		var other = existing(DayOfWeek.MONDAY, 12, 16);
		given(storeAccess.canAccess(otherStoreId)).willReturn(false);
		given(shifts.findByEmployeeAndWeek(assignment.employeeId(), week)).willReturn(List.of(other));

		assertThatThrownBy(() -> rules().check(assignment, candidate(DayOfWeek.MONDAY, 10, 14)))
				.isInstanceOfSatisfying(ShiftOverlapException.class, ex -> {
					assertThat(ex.properties()).doesNotContainKeys("conflictingStoreId", "conflictingStoreName")
							.containsEntry("conflictingShiftId", other.id())
							.containsEntry("conflictingDayOfWeek", 1)
							.containsEntry("conflictingStartTime", "12:00")
							.containsEntry("conflictingEndTime", "16:00")
							.containsEntry("conflictingStoreHidden", true);
				});
		verify(getStore, never()).get(otherStoreId);
	}

}
