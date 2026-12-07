package com.frcalderon.shiftplanner.schedule.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.schedule.domain.exception.InvalidScheduleException;

class DayHoursTest {

	private static void assertInvalid(Runnable action, String field, String code) {
		assertThatThrownBy(action::run).isInstanceOfSatisfying(InvalidScheduleException.class, ex -> {
			assertThat(ex.field()).isEqualTo(field);
			assertThat(ex.code()).isEqualTo(code);
		});
	}

	@Test
	void containsIsInclusiveAtBothEdgesAndFalseOutsideOrWhenClosed() {
		var day = DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(21, 0));

		assertThat(day.contains(LocalTime.of(9, 0), LocalTime.of(21, 0))).isTrue();
		assertThat(day.contains(LocalTime.of(10, 0), LocalTime.of(12, 0))).isTrue();
		assertThat(day.contains(LocalTime.of(8, 45), LocalTime.of(12, 0))).isFalse();
		assertThat(day.contains(LocalTime.of(18, 0), LocalTime.of(21, 15))).isFalse();
		assertThat(DayHours.closed(DayOfWeek.MONDAY).contains(LocalTime.of(10, 0), LocalTime.of(12, 0))).isFalse();
	}

	@Test
	void acceptsOpenDayOnTheGrid() {
		var day = DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(23, 45));

		assertThat(day.closed()).isFalse();
		assertThat(day.closesAt()).isEqualTo(LocalTime.of(23, 45));
	}

	@Test
	void acceptsClosedDayWithoutHours() {
		assertThat(DayHours.closed(DayOfWeek.SUNDAY).opensAt()).isNull();
	}

	@Test
	void rejectsOpenDayWithoutHours() {
		assertInvalid(() -> DayHours.open(DayOfWeek.MONDAY, null, LocalTime.of(10, 0)), "opensAt", "Required");
		assertInvalid(() -> DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0), null), "closesAt", "Required");
	}

	@Test
	void rejectsClosedDayWithHours() {
		assertInvalid(() -> new DayHours(DayOfWeek.MONDAY, true, LocalTime.of(9, 0), null), "opensAt", "UnexpectedTime");
		assertInvalid(() -> new DayHours(DayOfWeek.MONDAY, true, null, LocalTime.of(9, 0)), "closesAt", "UnexpectedTime");
	}

	@Test
	void rejectsEqualOrReversedRange() {
		assertInvalid(() -> DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 0)),
				"closesAt", "InvalidTimeRange");
		assertInvalid(() -> DayHours.open(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(9, 0)),
				"closesAt", "InvalidTimeRange");
	}

	@Test
	void rejectsTimesOffTheGridOrWithSeconds() {
		assertInvalid(() -> DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 7), LocalTime.of(18, 0)),
				"opensAt", "InvalidTimeGranularity");
		assertInvalid(() -> DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(18, 10)),
				"closesAt", "InvalidTimeGranularity");
		assertInvalid(() -> DayHours.open(DayOfWeek.MONDAY, LocalTime.of(9, 0, 30), LocalTime.of(18, 0)),
				"opensAt", "InvalidTimeGranularity");
	}

	@Test
	void rejectsMissingDay() {
		assertInvalid(() -> DayHours.closed(null), "dayOfWeek", "Required");
	}

}
