package com.frcalderon.shiftplanner.week.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Comparator;

public record PublishedShift(DayOfWeek day, LocalTime start, LocalTime end) {

	public static final Comparator<PublishedShift> ORDER = Comparator.comparing(PublishedShift::day)
			.thenComparing(PublishedShift::start).thenComparing(PublishedShift::end);

}
