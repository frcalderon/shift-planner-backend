package com.frcalderon.shiftplanner.schedule.domain;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.frcalderon.shiftplanner.schedule.domain.exception.InvalidScheduleException;

public record WeeklyHours(List<DayHours> days) {

	public WeeklyHours {
		if (days == null || days.size() != DayOfWeek.values().length) {
			throw new InvalidScheduleException("days", "InvalidDayCount", "days must contain exactly 7 days");
		}
		Set<DayOfWeek> seen = EnumSet.noneOf(DayOfWeek.class);
		for (int i = 0; i < days.size(); i++) {
			DayHours day = days.get(i);
			if (day == null) {
				throw new InvalidScheduleException("days[" + i + "]", "Required", "days[" + i + "] is required");
			}
			if (!seen.add(day.day())) {
				throw new InvalidScheduleException("days[" + i + "].dayOfWeek", "DuplicateDay",
						"dayOfWeek " + day.day().getValue() + " appears more than once");
			}
		}
		days = days.stream().sorted(Comparator.comparing(DayHours::day)).toList();
	}

	public DayHours forDay(DayOfWeek day) {
		return days.get(day.ordinal());
	}

	public static WeeklyHours allClosed() {
		return new WeeklyHours(Arrays.stream(DayOfWeek.values()).map(DayHours::closed).toList());
	}

}
