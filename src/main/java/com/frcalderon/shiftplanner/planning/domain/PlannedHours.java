package com.frcalderon.shiftplanner.planning.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PlannedHours {

	private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);

	private PlannedHours() {
	}

	public static BigDecimal of(Collection<Shift> shifts) {
		return toHours(shifts.stream().mapToLong(Shift::durationMinutes).sum());
	}

	public static Map<UUID, BigDecimal> byAssignment(Collection<Shift> shifts) {
		Map<UUID, Long> minutes = new HashMap<>();
		for (Shift shift : shifts) {
			minutes.merge(shift.assignmentId(), shift.durationMinutes(), Long::sum);
		}
		Map<UUID, BigDecimal> hours = new HashMap<>();
		minutes.forEach((assignmentId, total) -> hours.put(assignmentId, toHours(total)));
		return hours;
	}

	private static BigDecimal toHours(long minutes) {
		return BigDecimal.valueOf(minutes).divide(MINUTES_PER_HOUR, 2, RoundingMode.UNNECESSARY);
	}

}
