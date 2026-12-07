package com.frcalderon.shiftplanner.planning.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.planning.domain.exception.InvalidAssignmentException;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

class WeeklyAssignmentTest {

	private static WeeklyAssignment with(BigDecimal hours) {
		return new WeeklyAssignment(null, UUID.randomUUID(), UUID.randomUUID(), new IsoWeek(2026, 43), hours, null);
	}

	private static void assertInvalid(BigDecimal hours, String code) {
		assertThatThrownBy(() -> with(hours)).isInstanceOfSatisfying(InvalidAssignmentException.class, ex -> {
			assertThat(ex.field()).isEqualTo("contractedHours");
			assertThat(ex.code()).isEqualTo(code);
		});
	}

	@Test
	void normalizesHoursToTwoDecimals() {
		assertThat(with(new BigDecimal("37.5")).contractedHours()).isEqualTo(new BigDecimal("37.50"));
		assertThat(with(BigDecimal.TEN).contractedHours().scale()).isEqualTo(2);
		assertThat(with(new BigDecimal("12.500")).contractedHours()).isEqualTo(new BigDecimal("12.50"));
	}

	@Test
	void acceptsTheLimits() {
		assertThat(with(BigDecimal.ZERO).contractedHours()).isEqualByComparingTo("0");
		assertThat(with(new BigDecimal("168")).contractedHours()).isEqualByComparingTo("168");
	}

	@Test
	void rejectsNull() {
		assertInvalid(null, "NotNull");
	}

	@Test
	void rejectsNegative() {
		assertInvalid(new BigDecimal("-0.01"), "Min");
	}

	@Test
	void rejectsMoreThan168() {
		assertInvalid(new BigDecimal("168.01"), "Max");
	}

	@Test
	void rejectsMoreThanTwoDecimals() {
		assertInvalid(new BigDecimal("1.234"), "Scale");
	}

}
