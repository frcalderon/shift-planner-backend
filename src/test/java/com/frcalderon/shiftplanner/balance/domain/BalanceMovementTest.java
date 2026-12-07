package com.frcalderon.shiftplanner.balance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;

class BalanceMovementTest {

	private static final UUID EMPLOYEE = UUID.randomUUID();
	private static final UUID STORE = UUID.randomUUID();

	private static BalanceMovement adjustment(String hours, String reason) {
		return new BalanceMovement(null, EMPLOYEE, hours == null ? null : new BigDecimal(hours),
				BalanceMovementType.MANUAL_ADJUSTMENT, reason, null, null, null, null, null);
	}

	private static BalanceMovement closure(Integer year, Integer week, UUID store) {
		return new BalanceMovement(null, EMPLOYEE, new BigDecimal("1.5"), BalanceMovementType.WEEK_CLOSURE,
				"Week closure", year, week, store, null, null);
	}

	@Test
	void aValidAdjustmentIsAccepted() {
		BalanceMovement movement = adjustment("-2.5", "Correction");

		assertThat(movement.hoursAmount()).isEqualTo(new BigDecimal("-2.50"));
		assertThat(movement.id()).isNull();
		assertThat(movement.createdAt()).isNull();
	}

	@ParameterizedTest
	@CsvSource({ "1, 1.00", "-1, -1.00", "0.25, 0.25", "1E+1, 10.00", "9999.99, 9999.99", "-9999.99, -9999.99",
			"1.500, 1.50" })
	void normalizesHoursToTwoDecimals(String input, String expected) {
		BalanceMovement movement = adjustment(input, "Correction");

		assertThat(movement.hoursAmount()).isEqualTo(new BigDecimal(expected));
		assertThat(movement.hoursAmount().scale()).isEqualTo(2);
	}

	@Test
	void nullZeroScaleAndRangeOfHoursAreRejected() {
		assertRejected(() -> adjustment(null, "r"), "hoursAmount", "NotNull");
		assertRejected(() -> adjustment("0", "r"), "hoursAmount", "NotZero");
		assertRejected(() -> adjustment("0.00", "r"), "hoursAmount", "NotZero");
		assertRejected(() -> adjustment("1.001", "r"), "hoursAmount", "Scale");
		assertRejected(() -> adjustment("10000", "r"), "hoursAmount", "Max");
		assertRejected(() -> adjustment("-10000", "r"), "hoursAmount", "Max");
		assertRejected(() -> adjustment("9999.995", "r"), "hoursAmount", "Scale");
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " ", "\t", "a\u0000b" })
	void blankOrInvalidReasonIsRejected(String reason) {
		assertThatThrownBy(() -> adjustment("1", reason)).isInstanceOf(InvalidBalanceMovementException.class);
	}

	@Test
	void reasonIsLimitedTo500Characters() {
		assertThat(adjustment("1", "a".repeat(500))).isNotNull();
		assertRejected(() -> adjustment("1", "a".repeat(501)), "reason", "Size");
	}

	@Test
	void aWeekClosureRequiresYearWeekAndStore() {
		assertThat(closure(2026, 43, STORE)).isNotNull();
		assertThat(closure(2026, 1, STORE)).isNotNull();
		assertThat(closure(2026, 53, STORE)).isNotNull();
		assertRejected(() -> closure(null, 43, STORE), "year", "NotNull");
		assertRejected(() -> closure(2026, null, STORE), "weekNumber", "NotNull");
		assertRejected(() -> closure(2026, 0, STORE), "weekNumber", "Range");
		assertRejected(() -> closure(2026, 54, STORE), "weekNumber", "Range");
		assertRejected(() -> closure(2026, 43, null), "storeId", "NotNull");
		assertRejected(() -> closure(2025, 53, STORE), "weekNumber", "InvalidIsoWeek");
		assertRejected(() -> closure(10000, 1, STORE), "year", "InvalidIsoWeek");
	}

	@Test
	void aManualAdjustmentMustNotCarryWeekNorStore() {
		assertRejected(() -> new BalanceMovement(null, EMPLOYEE, BigDecimal.ONE, BalanceMovementType.MANUAL_ADJUSTMENT,
				"r", 2026, null, null, null, null), "year", "Null");
		assertRejected(() -> new BalanceMovement(null, EMPLOYEE, BigDecimal.ONE, BalanceMovementType.MANUAL_ADJUSTMENT,
				"r", null, 3, null, null, null), "weekNumber", "Null");
		assertRejected(() -> new BalanceMovement(null, EMPLOYEE, BigDecimal.ONE, BalanceMovementType.MANUAL_ADJUSTMENT,
				"r", null, null, STORE, null, null), "storeId", "Null");
	}

	@Test
	void employeeAndTypeAreRequired() {
		assertRejected(() -> new BalanceMovement(null, null, BigDecimal.ONE, BalanceMovementType.MANUAL_ADJUSTMENT,
				"r", null, null, null, null, null), "employeeId", "NotNull");
		assertRejected(() -> new BalanceMovement(null, EMPLOYEE, BigDecimal.ONE, null, "r", null, null, null, null, null),
				"type", "NotNull");
	}

	private static void assertRejected(Runnable creation, String field, String code) {
		assertThatThrownBy(creation::run).isInstanceOfSatisfying(InvalidBalanceMovementException.class, ex -> {
			assertThat(ex.field()).isEqualTo(field);
			assertThat(ex.code()).isEqualTo(code);
		});
	}

}
