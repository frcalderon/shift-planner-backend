package com.frcalderon.shiftplanner.shared.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.IsoFields;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public record IsoWeek(int year, int week) {

	public static final int MIN_YEAR = 1;
	public static final int MAX_YEAR = 9999;

	public IsoWeek {
		if (year < MIN_YEAR || year > MAX_YEAR) {
			throw new DomainValidationException("year", "InvalidIsoWeek",
					"year must be between " + MIN_YEAR + " and " + MAX_YEAR);
		}
		if (week < 1 || week > weeksIn(year)) {
			throw new DomainValidationException("week", "InvalidIsoWeek",
					"week must be between 1 and " + weeksIn(year) + " for ISO year " + year);
		}
	}

	public static IsoWeek of(LocalDate date) {
		return new IsoWeek(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
	}

	public LocalDate monday() {
		return LocalDate.of(year, 1, 4).with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, week)
				.with(DayOfWeek.MONDAY);
	}

	public boolean hasEndedBy(LocalDate today) {
		return today.isAfter(monday().plusDays(6));
	}

	private static int weeksIn(int year) {
		return LocalDate.of(year, 12, 28).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
	}

}
