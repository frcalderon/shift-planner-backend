package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.week.domain.PublishedShift;

class PublishedShiftsCodecTest {

	private static PublishedShift shift(DayOfWeek day, String start, String end) {
		return new PublishedShift(day, LocalTime.parse(start), LocalTime.parse(end));
	}

	@Test
	void encodesTheCanonicalOrderedForm() {
		var text = PublishedShiftsCodec.encode(List.of(shift(DayOfWeek.WEDNESDAY, "09:45", "14:00"),
				shift(DayOfWeek.MONDAY, "17:00", "21:00"), shift(DayOfWeek.MONDAY, "09:00", "13:00")));

		assertThat(text).isEqualTo("1 09:00-13:00,1 17:00-21:00,3 09:45-14:00");
	}

	@Test
	void roundTripsShifts() {
		var shifts = List.of(shift(DayOfWeek.MONDAY, "09:00", "13:00"), shift(DayOfWeek.MONDAY, "17:00", "21:00"),
				shift(DayOfWeek.SUNDAY, "00:00", "23:45"));

		assertThat(PublishedShiftsCodec.decode(PublishedShiftsCodec.encode(shifts))).isEqualTo(shifts);
	}

	@Test
	void noShiftsIsTheEmptyString() {
		assertThat(PublishedShiftsCodec.encode(List.of())).isEmpty();
		assertThat(PublishedShiftsCodec.decode("")).isEmpty();
	}

}
