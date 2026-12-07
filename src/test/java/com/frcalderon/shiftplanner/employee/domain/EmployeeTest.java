package com.frcalderon.shiftplanner.employee.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.frcalderon.shiftplanner.employee.domain.exception.InvalidEmployeeException;

class EmployeeTest {

	private static final BigDecimal HOURS = new BigDecimal("40.00");

	@Test
	void aNewEmployeeHasNoIdNorAudit() {
		Employee employee = new Employee(null, "Ana", "ana@example.com", HOURS, null, null);

		assertThat(employee.id()).isNull();
		assertThat(employee.audit()).isNull();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " ", "\t", "\n" })
	void rejectsMissingOrBlankName(String name) {
		assertRejected(() -> new Employee(null, name, "ana@example.com", HOURS, null, null), "name", "Blank");
	}

	@Test
	void rejectsNullCharactersAndTooLongName() {
		assertRejected(() -> new Employee(null, "a\u0000b", "ana@example.com", HOURS, null, null), "name", "InvalidCharacter");
		assertRejected(() -> new Employee(null, "a".repeat(101), "ana@example.com", HOURS, null, null), "name", "Size");
		assertThat(new Employee(null, "a".repeat(100), "ana@example.com", HOURS, null, null)).isNotNull();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " ", "\t" })
	void rejectsMissingOrBlankEmail(String email) {
		assertRejected(() -> new Employee(null, "Ana", email, HOURS, null, null), "email", "Blank");
	}

	@ParameterizedTest
	@ValueSource(strings = { "ana", "ana@", "@example.com", "ana@example", "ana@@example.com", "a na@example.com",
			"ana@exa mple.com", "ana@.com", "ana@example..com", "ana@example.com " })
	void rejectsMalformedEmail(String email) {
		assertRejected(() -> new Employee(null, "Ana", email, HOURS, null, null), "email", "InvalidFormat");
	}

	@Test
	void rejectsNullCharacterAndTooLongEmail() {
		assertRejected(() -> new Employee(null, "Ana", "a\u0000@example.com", HOURS, null, null), "email", "InvalidCharacter");
		String tooLong = "a".repeat(243) + "@example.com";
		assertRejected(() -> new Employee(null, "Ana", tooLong, HOURS, null, null), "email", "Size");
		String maxLength = "a".repeat(242) + "@example.com";
		assertThat(new Employee(null, "Ana", maxLength, HOURS, null, null).email()).hasSize(254);
	}

	@Test
	void keepsTheEmailAsWritten() {
		assertThat(new Employee(null, "Ana", "Ana.Lopez+x@Example.COM", HOURS, null, null).email())
				.isEqualTo("Ana.Lopez+x@Example.COM");
	}

	@Test
	void rejectsMissingHours() {
		assertRejected(() -> new Employee(null, "Ana", "ana@example.com", null, null, null), "defaultContractedHours", "NotNull");
	}

	@ParameterizedTest
	@ValueSource(strings = { "-0.01", "-1", "-168" })
	void rejectsNegativeHours(String hours) {
		assertRejected(() -> new Employee(null, "Ana", "ana@example.com", new BigDecimal(hours), null, null),
				"defaultContractedHours", "Min");
	}

	@ParameterizedTest
	@ValueSource(strings = { "168.01", "169", "1000" })
	void rejectsHoursOverTheMaximum(String hours) {
		assertRejected(() -> new Employee(null, "Ana", "ana@example.com", new BigDecimal(hours), null, null),
				"defaultContractedHours", "Max");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0.001", "40.125", "1E-3" })
	void rejectsMoreThanTwoDecimals(String hours) {
		assertRejected(() -> new Employee(null, "Ana", "ana@example.com", new BigDecimal(hours), null, null),
				"defaultContractedHours", "Scale");
	}

	@ParameterizedTest
	@CsvSource({ "0, 0.00", "168, 168.00", "10, 10.00", "37.5, 37.50", "37.50, 37.50", "37.500, 37.50", "1E+1, 10.00",
			"0.01, 0.01" })
	void normalizesHoursToTwoDecimals(String input, String expected) {
		Employee employee = new Employee(null, "Ana", "ana@example.com", new BigDecimal(input), null, null);

		assertThat(employee.defaultContractedHours()).isEqualTo(new BigDecimal(expected));
		assertThat(employee.defaultContractedHours().scale()).isEqualTo(2);
	}

	@Test
	void currentBalanceDefaultsToZeroWithTwoDecimals() {
		Employee employee = new Employee(null, "Ana", "ana@example.com", HOURS, null, null);

		assertThat(employee.currentBalance()).isEqualTo(new BigDecimal("0.00"));
		assertThat(employee.currentBalance().scale()).isEqualTo(2);
	}

	@Test
	void currentBalanceIsKeptAndNormalized() {
		Employee employee = new Employee(null, "Ana", "ana@example.com", HOURS, new BigDecimal("-2.5"), null);

		assertThat(employee.currentBalance()).isEqualTo(new BigDecimal("-2.50"));
		assertThat(employee.currentBalance().scale()).isEqualTo(2);
	}

	private static void assertRejected(Runnable creation, String field, String code) {
		assertThatThrownBy(creation::run).isInstanceOfSatisfying(InvalidEmployeeException.class, ex -> {
			assertThat(ex.field()).isEqualTo(field);
			assertThat(ex.code()).isEqualTo(code);
		});
	}

}
