package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import com.frcalderon.shiftplanner.week.domain.PublishedShift;

// Canonical ordered text of the shifts of a snapshot: "1 09:00-13:00,1 17:00-21:00"; empty when there are none
final class PublishedShiftsCodec {

	private PublishedShiftsCodec() {
	}

	static String encode(List<PublishedShift> shifts) {
		return shifts.stream().sorted(PublishedShift.ORDER)
				.map(shift -> shift.day().getValue() + " " + shift.start() + "-" + shift.end())
				.collect(Collectors.joining(","));
	}

	static List<PublishedShift> decode(String text) {
		if (text.isEmpty()) {
			return List.of();
		}
		return Arrays.stream(text.split(",")).map(item -> {
			var dayAndRange = item.split(" ");
			var range = dayAndRange[1].split("-");
			return new PublishedShift(DayOfWeek.of(Integer.parseInt(dayAndRange[0])), LocalTime.parse(range[0]),
					LocalTime.parse(range[1]));
		}).toList();
	}

}
