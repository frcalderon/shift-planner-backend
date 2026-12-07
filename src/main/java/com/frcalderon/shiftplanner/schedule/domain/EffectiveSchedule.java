package com.frcalderon.shiftplanner.schedule.domain;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public record EffectiveSchedule(IsoWeek week, Source source, WeeklyHours hours) {

	public enum Source {
		OVERRIDE, DEFAULT
	}

}
