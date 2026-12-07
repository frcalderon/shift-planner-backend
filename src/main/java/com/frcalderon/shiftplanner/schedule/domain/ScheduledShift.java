package com.frcalderon.shiftplanner.schedule.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public record ScheduledShift(UUID shiftId, IsoWeek week, DayOfWeek day, LocalTime startTime, LocalTime endTime) {

}
