package com.frcalderon.shiftplanner.employee.domain;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.regex.Pattern;

import com.frcalderon.shiftplanner.employee.domain.exception.InvalidEmployeeException;
import com.frcalderon.shiftplanner.shared.domain.Audit;

public record Employee(UUID id, String name, String email, BigDecimal defaultContractedHours, BigDecimal currentBalance,
		Audit audit) {

	public static final BigDecimal MAX_CONTRACTED_HOURS = BigDecimal.valueOf(168);

	private static final int NAME_MAX_LENGTH = 100;
	private static final int EMAIL_MAX_LENGTH = 254;
	private static final Pattern EMAIL_FORMAT = Pattern.compile("^[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+$");

	public Employee {
		if (name == null || name.isBlank()) {
			throw new InvalidEmployeeException("name", "Blank", "name must not be blank");
		}
		// PostgreSQL rejects NUL in text columns: without this check it would end in a 500
		if (name.indexOf('\0') >= 0) {
			throw new InvalidEmployeeException("name", "InvalidCharacter", "name must not contain null characters");
		}
		if (name.length() > NAME_MAX_LENGTH) {
			throw new InvalidEmployeeException("name", "Size", "name must have at most " + NAME_MAX_LENGTH + " characters");
		}
		if (email == null || email.isBlank()) {
			throw new InvalidEmployeeException("email", "Blank", "email must not be blank");
		}
		if (email.indexOf('\0') >= 0) {
			throw new InvalidEmployeeException("email", "InvalidCharacter", "email must not contain null characters");
		}
		if (email.length() > EMAIL_MAX_LENGTH) {
			throw new InvalidEmployeeException("email", "Size", "email must have at most " + EMAIL_MAX_LENGTH + " characters");
		}
		if (!EMAIL_FORMAT.matcher(email).matches()) {
			throw new InvalidEmployeeException("email", "InvalidFormat", "email must be a valid email address");
		}
		if (defaultContractedHours == null) {
			throw new InvalidEmployeeException("defaultContractedHours", "NotNull", "defaultContractedHours must not be null");
		}
		if (defaultContractedHours.signum() < 0) {
			throw new InvalidEmployeeException("defaultContractedHours", "Min", "defaultContractedHours must not be negative");
		}
		if (defaultContractedHours.compareTo(MAX_CONTRACTED_HOURS) > 0) {
			throw new InvalidEmployeeException("defaultContractedHours", "Max",
					"defaultContractedHours must not exceed " + MAX_CONTRACTED_HOURS);
		}
		if (defaultContractedHours.stripTrailingZeros().scale() > 2) {
			throw new InvalidEmployeeException("defaultContractedHours", "Scale",
					"defaultContractedHours must have at most 2 decimals");
		}
		defaultContractedHours = defaultContractedHours.setScale(2);
		// read-only for clients: owned by the balance ledger, never validated nor written through save
		currentBalance = currentBalance == null ? BigDecimal.ZERO.setScale(2) : currentBalance.setScale(2);
	}

}
