package com.frcalderon.shiftplanner.planning.domain;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.UUID;

import com.frcalderon.shiftplanner.planning.domain.exception.InvalidShiftException;
import com.frcalderon.shiftplanner.shared.domain.Audit;

public record Shift(UUID id, UUID assignmentId, DayOfWeek day, LocalTime startTime, LocalTime endTime, Audit audit) {

	private static final int GRANULARITY_MINUTES = 15;

	public Shift {
		if (day == null) {
			throw new InvalidShiftException("dayOfWeek", "Required", "dayOfWeek is required");
		}
		requireOnGrid("startTime", startTime);
		requireOnGrid("endTime", endTime);
		if (!startTime.isBefore(endTime)) {
			throw new InvalidShiftException("endTime", "InvalidTimeRange", "endTime must be after startTime");
		}
	}

	private static void requireOnGrid(String field, LocalTime time) {
		if (time == null) {
			throw new InvalidShiftException(field, "Required", field + " is required");
		}
		if (time.getSecond() != 0 || time.getNano() != 0 || time.getMinute() % GRANULARITY_MINUTES != 0) {
			throw new InvalidShiftException(field, "InvalidTimeGranularity",
					field + " must be a multiple of " + GRANULARITY_MINUTES + " minutes");
		}
	}

	public boolean overlaps(Shift other) {
		return day == other.day && startTime.isBefore(other.endTime) && other.startTime.isBefore(endTime);
	}

	public long durationMinutes() {
		return Duration.between(startTime, endTime).toMinutes();
	}

}
