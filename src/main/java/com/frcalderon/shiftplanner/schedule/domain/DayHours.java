package com.frcalderon.shiftplanner.schedule.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;

import com.frcalderon.shiftplanner.schedule.domain.exception.InvalidScheduleException;

public record DayHours(DayOfWeek day, boolean closed, LocalTime opensAt, LocalTime closesAt) {

	private static final int GRANULARITY_MINUTES = 15;

	public DayHours {
		if (day == null) {
			throw new InvalidScheduleException("dayOfWeek", "Required", "dayOfWeek is required");
		}
		if (closed) {
			if (opensAt != null) {
				throw new InvalidScheduleException("opensAt", "UnexpectedTime", "opensAt must be empty for a closed day");
			}
			if (closesAt != null) {
				throw new InvalidScheduleException("closesAt", "UnexpectedTime", "closesAt must be empty for a closed day");
			}
		}
		else {
			requireOnGrid("opensAt", opensAt);
			requireOnGrid("closesAt", closesAt);
			if (!opensAt.isBefore(closesAt)) {
				throw new InvalidScheduleException("closesAt", "InvalidTimeRange", "closesAt must be after opensAt");
			}
		}
	}

	public boolean contains(LocalTime start, LocalTime end) {
		return !closed && !start.isBefore(opensAt) && !end.isAfter(closesAt);
	}

	public static DayHours closed(DayOfWeek day) {
		return new DayHours(day, true, null, null);
	}

	public static DayHours open(DayOfWeek day, LocalTime opensAt, LocalTime closesAt) {
		return new DayHours(day, false, opensAt, closesAt);
	}

	private static void requireOnGrid(String field, LocalTime time) {
		if (time == null) {
			throw new InvalidScheduleException(field, "Required", field + " is required for an open day");
		}
		if (time.getSecond() != 0 || time.getNano() != 0 || time.getMinute() % GRANULARITY_MINUTES != 0) {
			throw new InvalidScheduleException(field, "InvalidTimeGranularity",
					field + " must be a multiple of " + GRANULARITY_MINUTES + " minutes");
		}
	}

}
