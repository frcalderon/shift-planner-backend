package com.frcalderon.shiftplanner.balance.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

public record BalanceMovement(UUID id, UUID employeeId, BigDecimal hoursAmount, BalanceMovementType type,
		String reason, Integer year, Integer weekNumber, UUID storeId, Instant createdAt, String createdBy) {

	public static final BigDecimal MAX_HOURS = new BigDecimal("9999.99");

	private static final int REASON_MAX_LENGTH = 500;

	public BalanceMovement {
		if (employeeId == null) {
			throw new InvalidBalanceMovementException("employeeId", "NotNull", "employeeId must not be null");
		}
		if (hoursAmount == null) {
			throw new InvalidBalanceMovementException("hoursAmount", "NotNull", "hoursAmount must not be null");
		}
		if (hoursAmount.signum() == 0) {
			throw new InvalidBalanceMovementException("hoursAmount", "NotZero", "hoursAmount must not be zero");
		}
		if (hoursAmount.stripTrailingZeros().scale() > 2) {
			throw new InvalidBalanceMovementException("hoursAmount", "Scale", "hoursAmount must have at most 2 decimals");
		}
		if (hoursAmount.abs().compareTo(MAX_HOURS) > 0) {
			throw new InvalidBalanceMovementException("hoursAmount", "Max",
					"hoursAmount must not exceed " + MAX_HOURS + " in absolute value");
		}
		hoursAmount = hoursAmount.setScale(2);
		if (type == null) {
			throw new InvalidBalanceMovementException("type", "NotNull", "type must not be null");
		}
		if (reason == null || reason.isBlank()) {
			throw new InvalidBalanceMovementException("reason", "Blank", "reason must not be blank");
		}
		// PostgreSQL rejects NUL in text columns: without this check it would end in a 500
		if (reason.indexOf('\0') >= 0) {
			throw new InvalidBalanceMovementException("reason", "InvalidCharacter", "reason must not contain null characters");
		}
		if (reason.length() > REASON_MAX_LENGTH) {
			throw new InvalidBalanceMovementException("reason", "Size",
					"reason must have at most " + REASON_MAX_LENGTH + " characters");
		}
		if (type == BalanceMovementType.WEEK_CLOSURE) {
			if (year == null) {
				throw new InvalidBalanceMovementException("year", "NotNull", "year is required for a week closure");
			}
			if (weekNumber == null) {
				throw new InvalidBalanceMovementException("weekNumber", "NotNull", "weekNumber is required for a week closure");
			}
			if (weekNumber < 1 || weekNumber > 53) {
				throw new InvalidBalanceMovementException("weekNumber", "Range", "weekNumber must be between 1 and 53");
			}
			if (storeId == null) {
				throw new InvalidBalanceMovementException("storeId", "NotNull", "storeId is required for a week closure");
			}
			try {
				new IsoWeek(year, weekNumber);
			}
			catch (DomainValidationException ex) {
				throw new InvalidBalanceMovementException("week".equals(ex.field()) ? "weekNumber" : ex.field(),
						"InvalidIsoWeek", ex.getMessage());
			}
		}
		else {
			if (year != null) {
				throw new InvalidBalanceMovementException("year", "Null", "year must be null for a manual adjustment");
			}
			if (weekNumber != null) {
				throw new InvalidBalanceMovementException("weekNumber", "Null", "weekNumber must be null for a manual adjustment");
			}
			if (storeId != null) {
				throw new InvalidBalanceMovementException("storeId", "Null", "storeId must be null for a manual adjustment");
			}
		}
	}

}
