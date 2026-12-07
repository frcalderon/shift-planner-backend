package com.frcalderon.shiftplanner.schedule.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.ScheduledShift;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.exception.ScheduleConflictsWithShiftsException;
import com.frcalderon.shiftplanner.schedule.domain.repository.ScheduledShiftsQuery;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;

@ExtendWith(MockitoExtension.class)
class ScheduleChangeGuardTest {

	@Mock
	private ScheduledShiftsQuery scheduledShifts;

	@Mock
	private StoreScheduleRepository schedules;

	@Mock
	private StoreDefaultHoursRepository defaultHours;

	@Mock
	private WeekLockGuard weekLock;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek current = new IsoWeek(2026, 43);
	private final IsoWeek next = new IsoWeek(2026, 44);
	private final IsoWeek later = new IsoWeek(2026, 45);
	private final Clock clock = Clock.fixed(Instant.parse("2026-10-21T10:00:00Z"), ZoneId.of("Europe/Madrid"));

	private ScheduleChangeGuard guardAt(String instant) {
		return new ScheduleChangeGuard(scheduledShifts, schedules, defaultHours, weekLock,
				Clock.fixed(Instant.parse(instant), ZoneId.of("Europe/Madrid")));
	}

	private ScheduleChangeGuard guard() {
		return new ScheduleChangeGuard(scheduledShifts, schedules, defaultHours, weekLock, clock);
	}

	private static WeeklyHours open(int opensAt, int closesAt) {
		return new WeeklyHours(Arrays.stream(DayOfWeek.values())
				.map(d -> DayHours.open(d, LocalTime.of(opensAt, 0), LocalTime.of(closesAt, 0))).toList());
	}

	private static ScheduledShift shift(IsoWeek week, DayOfWeek day, int start, int end) {
		return new ScheduledShift(UUID.randomUUID(), week, day, LocalTime.of(start, 0), LocalTime.of(end, 0));
	}

	@Test
	void defaultChangeWithShiftsInsideTheNewHoursPasses() {
		given(scheduledShifts.findByStoreFromWeek(storeId, current))
				.willReturn(List.of(shift(current, DayOfWeek.MONDAY, 9, 21), shift(next, DayOfWeek.TUESDAY, 10, 12)));
		given(schedules.findOverrideWeeksFrom(storeId, current)).willReturn(Set.of());
		given(weekLock.closedWeeks(any(), any())).willReturn(Set.of());

		assertThatCode(() -> guard().checkDefaultHours(storeId, open(9, 21))).doesNotThrowAnyException();
	}

	@Test
	void defaultChangeLooksFromTheCurrentIsoWeekAndListsTheConflictingShifts() {
		var early = shift(current, DayOfWeek.MONDAY, 8, 12);
		var late = shift(next, DayOfWeek.FRIDAY, 18, 22);
		var fine = shift(next, DayOfWeek.FRIDAY, 10, 14);
		given(scheduledShifts.findByStoreFromWeek(storeId, current)).willReturn(List.of(early, fine, late));
		given(schedules.findOverrideWeeksFrom(storeId, current)).willReturn(Set.of());
		given(weekLock.closedWeeks(any(), any())).willReturn(Set.of());

		assertThatThrownBy(() -> guard().checkDefaultHours(storeId, open(9, 21)))
				.isInstanceOfSatisfying(ScheduleConflictsWithShiftsException.class, ex -> {
					assertThat(ex.code()).isEqualTo("SCHEDULE_CONFLICTS_WITH_SHIFTS");
					assertThat(ex.properties()).containsEntry("shiftIds", List.of(early.shiftId(), late.shiftId()));
				});
	}

	@Test
	void defaultChangeIgnoresWeeksWithOverrideAndClosedWeeks() {
		var withOverride = shift(current, DayOfWeek.MONDAY, 6, 23);
		var inClosedWeek = shift(next, DayOfWeek.MONDAY, 6, 23);
		var open = shift(later, DayOfWeek.MONDAY, 10, 12);
		given(scheduledShifts.findByStoreFromWeek(storeId, current))
				.willReturn(List.of(withOverride, inClosedWeek, open));
		given(schedules.findOverrideWeeksFrom(storeId, current)).willReturn(Set.of(current));
		given(weekLock.closedWeeks(any(), any())).willReturn(Set.of(next));

		assertThatCode(() -> guard().checkDefaultHours(storeId, open(9, 21))).doesNotThrowAnyException();
	}

	@Test
	void isoBoundaryDatesStartFromWeek53OfTheIsoYearNotFromWeek1() {
		var w52 = new IsoWeek(2026, 52);
		var w53 = new IsoWeek(2026, 53);
		var nextYear = new IsoWeek(2027, 1);
		for (var instant : List.of("2026-12-31T10:00:00Z", "2027-01-01T10:00:00Z")) {
			var ignored = shift(w52, DayOfWeek.MONDAY, 6, 23);
			var inW53 = shift(w53, DayOfWeek.MONDAY, 6, 8);
			var inNextYear = shift(nextYear, DayOfWeek.MONDAY, 6, 8);
			given(scheduledShifts.findByStoreFromWeek(storeId, w53)).willReturn(List.of(inW53, inNextYear));
			given(schedules.findOverrideWeeksFrom(storeId, w53)).willReturn(Set.of());
			given(weekLock.closedWeeks(any(), any())).willReturn(Set.of());

			assertThatThrownBy(() -> guardAt(instant).checkDefaultHours(storeId, open(9, 21)))
					.isInstanceOfSatisfying(ScheduleConflictsWithShiftsException.class,
							ex -> assertThat(ex.properties())
									.containsEntry("shiftIds", List.of(inW53.shiftId(), inNextYear.shiftId())));
			assertThat(ignored.week()).isEqualTo(w52);
		}
	}

	@Test
	void defaultChangeToClosedDaysConflictsWithAnyShift() {
		var shift = shift(later, DayOfWeek.SUNDAY, 10, 12);
		given(scheduledShifts.findByStoreFromWeek(storeId, current)).willReturn(List.of(shift));
		given(schedules.findOverrideWeeksFrom(storeId, current)).willReturn(Set.of());
		given(weekLock.closedWeeks(any(), any())).willReturn(Set.of());

		assertThatThrownBy(() -> guard().checkDefaultHours(storeId, WeeklyHours.allClosed()))
				.isInstanceOf(ScheduleConflictsWithShiftsException.class);
	}

	@Test
	void defaultChangeWithoutFutureShiftsDoesNotLookUpOverridesOrClosures() {
		given(scheduledShifts.findByStoreFromWeek(storeId, current)).willReturn(List.of());

		assertThatCode(() -> guard().checkDefaultHours(storeId, WeeklyHours.allClosed())).doesNotThrowAnyException();
		verifyNoInteractions(schedules, weekLock);
	}

	@Test
	void weekOverrideReplacementChecksOnlyThatWeekAgainstTheNewHours() {
		var conflicting = shift(next, DayOfWeek.WEDNESDAY, 8, 10);
		given(scheduledShifts.findByStoreAndWeek(storeId, next))
				.willReturn(List.of(conflicting, shift(next, DayOfWeek.WEDNESDAY, 12, 14)));

		assertThatThrownBy(() -> guard().checkWeekOverride(storeId, next, open(9, 21)))
				.isInstanceOfSatisfying(ScheduleConflictsWithShiftsException.class,
						ex -> assertThat(ex.properties()).containsEntry("shiftIds", List.of(conflicting.shiftId())));
		assertThatCode(() -> guard().checkWeekOverride(storeId, next, open(8, 21))).doesNotThrowAnyException();
		verifyNoInteractions(weekLock, schedules);
	}

	@Test
	void overrideRemovalChecksThatWeekAgainstTheDefaultHours() {
		var conflicting = shift(next, DayOfWeek.WEDNESDAY, 8, 10);
		given(scheduledShifts.findByStoreAndWeek(storeId, next)).willReturn(List.of(conflicting));
		given(defaultHours.findByStoreId(storeId)).willReturn(Optional.of(open(9, 21)), Optional.of(open(8, 21)));

		assertThatThrownBy(() -> guard().checkOverrideRemoval(storeId, next))
				.isInstanceOf(ScheduleConflictsWithShiftsException.class);
		assertThatCode(() -> guard().checkOverrideRemoval(storeId, next)).doesNotThrowAnyException();
	}

	@Test
	void overrideRemovalWithoutDefaultHoursTreatsTheStoreAsClosed() {
		given(scheduledShifts.findByStoreAndWeek(storeId, next))
				.willReturn(List.of(shift(next, DayOfWeek.MONDAY, 9, 10)));
		given(defaultHours.findByStoreId(storeId)).willReturn(Optional.empty());

		assertThatThrownBy(() -> guard().checkOverrideRemoval(storeId, next))
				.isInstanceOf(ScheduleConflictsWithShiftsException.class);
	}

}
