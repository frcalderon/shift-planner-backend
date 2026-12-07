package com.frcalderon.shiftplanner.schedule.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.schedule.domain.exception.InvalidScheduleException;

class WeeklyHoursTest {

	private static List<DayHours> week() {
		return new ArrayList<>(Arrays.stream(DayOfWeek.values())
				.map(d -> DayHours.open(d, LocalTime.of(9, 0), LocalTime.of(18, 0))).toList());
	}

	@Test
	void sortsDaysFromMondayToSunday() {
		var shuffled = week();
		Collections.reverse(shuffled);

		assertThat(new WeeklyHours(shuffled).days()).extracting(DayHours::day).containsExactly(DayOfWeek.values());
	}

	@Test
	void forDayFindsTheDayRegardlessOfInputOrder() {
		var shuffled = week();
		Collections.reverse(shuffled);

		assertThat(new WeeklyHours(shuffled).forDay(DayOfWeek.WEDNESDAY).day()).isEqualTo(DayOfWeek.WEDNESDAY);
	}

	@Test
	void allClosedHasSevenClosedDays() {
		assertThat(WeeklyHours.allClosed().days()).hasSize(7).allMatch(DayHours::closed);
	}

	@Test
	void rejectsWrongNumberOfDays() {
		var six = week().subList(0, 6);
		var eight = week();
		eight.add(DayHours.closed(DayOfWeek.MONDAY));

		for (var days : List.of(six, eight, List.<DayHours>of())) {
			assertThatThrownBy(() -> new WeeklyHours(days)).isInstanceOfSatisfying(InvalidScheduleException.class,
					ex -> assertThat(ex.code()).isEqualTo("InvalidDayCount"));
		}
		assertThatThrownBy(() -> new WeeklyHours(null)).isInstanceOf(InvalidScheduleException.class);
	}

	@Test
	void rejectsDuplicateDays() {
		var days = week();
		days.set(6, DayHours.closed(DayOfWeek.MONDAY));

		assertThatThrownBy(() -> new WeeklyHours(days)).isInstanceOfSatisfying(InvalidScheduleException.class, ex -> {
			assertThat(ex.code()).isEqualTo("DuplicateDay");
			assertThat(ex.field()).isEqualTo("days[6].dayOfWeek");
		});
	}

}
