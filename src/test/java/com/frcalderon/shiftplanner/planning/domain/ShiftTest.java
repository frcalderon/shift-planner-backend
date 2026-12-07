package com.frcalderon.shiftplanner.planning.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.planning.domain.exception.InvalidShiftException;

class ShiftTest {

	private static Shift shift(DayOfWeek day, LocalTime start, LocalTime end) {
		return new Shift(null, UUID.randomUUID(), day, start, end, null);
	}

	private static void assertInvalid(DayOfWeek day, LocalTime start, LocalTime end, String field, String code) {
		assertThatThrownBy(() -> shift(day, start, end)).isInstanceOfSatisfying(InvalidShiftException.class, ex -> {
			assertThat(ex.field()).isEqualTo(field);
			assertThat(ex.code()).isEqualTo(code);
		});
	}

	@Test
	void acceptsAShiftOnTheGrid() {
		var shift = shift(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(23, 45));

		assertThat(shift.day()).isEqualTo(DayOfWeek.MONDAY);
	}

	@Test
	void rejectsOffGridTimes() {
		assertInvalid(DayOfWeek.MONDAY, LocalTime.of(9, 7), LocalTime.of(18, 0), "startTime", "InvalidTimeGranularity");
		assertInvalid(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(18, 10), "endTime", "InvalidTimeGranularity");
		assertInvalid(DayOfWeek.MONDAY, LocalTime.of(9, 0, 30), LocalTime.of(18, 0), "startTime",
				"InvalidTimeGranularity");
	}

	@Test
	void rejectsEmptyOrReversedRangesOnEndTime() {
		assertInvalid(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 0), "endTime", "InvalidTimeRange");
		assertInvalid(DayOfWeek.MONDAY, LocalTime.of(18, 0), LocalTime.of(9, 0), "endTime", "InvalidTimeRange");
	}

	@Test
	void rejectsNulls() {
		assertInvalid(null, LocalTime.of(9, 0), LocalTime.of(18, 0), "dayOfWeek", "Required");
		assertInvalid(DayOfWeek.MONDAY, null, LocalTime.of(18, 0), "startTime", "Required");
		assertInvalid(DayOfWeek.MONDAY, LocalTime.of(9, 0), null, "endTime", "Required");
	}

	@Test
	void overlapsOnlyWhenTheHalfOpenIntervalsIntersectOnTheSameDay() {
		var base = shift(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(14, 0));

		assertThat(base.overlaps(shift(DayOfWeek.MONDAY, LocalTime.of(12, 0), LocalTime.of(16, 0)))).isTrue();
		assertThat(base.overlaps(shift(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(10, 15)))).isTrue();
		assertThat(base.overlaps(shift(DayOfWeek.MONDAY, LocalTime.of(11, 0), LocalTime.of(12, 0)))).isTrue();
		assertThat(base.overlaps(shift(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(20, 0)))).isTrue();
		assertThat(base.overlaps(shift(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(14, 0)))).isTrue();
		assertThat(base.overlaps(shift(DayOfWeek.MONDAY, LocalTime.of(14, 0), LocalTime.of(18, 0)))).isFalse();
		assertThat(base.overlaps(shift(DayOfWeek.MONDAY, LocalTime.of(6, 0), LocalTime.of(10, 0)))).isFalse();
		assertThat(base.overlaps(shift(DayOfWeek.TUESDAY, LocalTime.of(10, 0), LocalTime.of(14, 0)))).isFalse();
	}

	@Test
	void durationIsInMinutes() {
		assertThat(shift(DayOfWeek.MONDAY, LocalTime.of(9, 45), LocalTime.of(14, 0)).durationMinutes())
				.isEqualTo(255);
	}

}
