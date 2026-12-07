package com.frcalderon.shiftplanner.planning.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PlannedHoursTest {

	private final UUID first = UUID.randomUUID();
	private final UUID second = UUID.randomUUID();

	private static Shift shift(UUID assignment, DayOfWeek day, LocalTime start, LocalTime end) {
		return new Shift(null, assignment, day, start, end, null);
	}

	private static Shift shift(UUID assignment, int startHour, int endHour) {
		return shift(assignment, DayOfWeek.MONDAY, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
	}

	@Test
	void noShiftsIsZeroWithTwoDecimals() {
		var hours = PlannedHours.of(List.of());

		assertThat(hours).isEqualTo(new BigDecimal("0.00"));
		assertThat(hours.scale()).isEqualTo(2);
	}

	@Test
	void quarterHoursAreExact() {
		assertThat(PlannedHours.of(List.of(shift(first, DayOfWeek.MONDAY, LocalTime.of(9, 45), LocalTime.of(14, 0)))))
				.isEqualTo(new BigDecimal("4.25"));
		assertThat(PlannedHours.of(List.of(shift(first, DayOfWeek.MONDAY, LocalTime.of(0, 0), LocalTime.of(0, 15)))))
				.isEqualTo(new BigDecimal("0.25"));
		assertThat(PlannedHours.of(List.of(shift(first, DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 45)))))
				.isEqualTo(new BigDecimal("0.75"));
	}

	@Test
	void splitShiftsAndDifferentDaysAddUp() {
		var shifts = List.of(shift(first, 9, 13), shift(first, 17, 21),
				shift(first, DayOfWeek.TUESDAY, LocalTime.of(10, 0), LocalTime.of(10, 30)));

		var hours = PlannedHours.of(shifts);

		assertThat(hours).isEqualTo(new BigDecimal("8.50"));
		assertThat(hours.scale()).isEqualTo(2);
	}

	@Test
	void wholeHoursKeepTwoDecimals() {
		assertThat(PlannedHours.of(List.of(shift(first, 9, 17))).toPlainString()).isEqualTo("8.00");
	}

	@Test
	void byAssignmentGroupsAndOnlyReturnsAssignmentsWithShifts() {
		var shifts = List.of(shift(first, 9, 13), shift(second, 9, 10), shift(first, 17, 18));

		var result = PlannedHours.byAssignment(shifts);

		assertThat(result).hasSize(2);
		assertThat(result.get(first)).isEqualTo(new BigDecimal("5.00"));
		assertThat(result.get(second)).isEqualTo(new BigDecimal("1.00"));
		assertThat(result.get(UUID.randomUUID())).isNull();
		assertThat(PlannedHours.byAssignment(List.of())).isEmpty();
	}

}
