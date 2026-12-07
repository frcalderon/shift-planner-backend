package com.frcalderon.shiftplanner.planning.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class AssignmentHoursTest {

	@Test
	void differenceIsPlannedMinusContracted() {
		assertThat(new AssignmentHours(new BigDecimal("30.00"), new BigDecimal("25.50")).difference())
				.isEqualTo(new BigDecimal("-4.50"));
		assertThat(new AssignmentHours(new BigDecimal("20.00"), new BigDecimal("24.25")).difference())
				.isEqualTo(new BigDecimal("4.25"));
		assertThat(new AssignmentHours(new BigDecimal("20.00"), new BigDecimal("20.00")).difference())
				.isEqualTo(new BigDecimal("0.00"));
	}

}
