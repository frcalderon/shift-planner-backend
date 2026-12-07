package com.frcalderon.shiftplanner.balance.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;
import com.frcalderon.shiftplanner.balance.domain.repository.BalanceMovementRepository;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

@ExtendWith(MockitoExtension.class)
class ListBalanceMovementsUseCaseTest {

	@Mock
	private EmployeeRepository employees;

	@Mock
	private BalanceMovementRepository movements;

	private final UUID employeeId = UUID.randomUUID();
	private final ZoneId madrid = ZoneId.of("Europe/Madrid");

	private ListBalanceMovementsUseCase useCase() {
		return new ListBalanceMovementsUseCase(employees, movements, madrid);
	}

	private void employeeExists() {
		given(employees.findById(employeeId)).willReturn(Optional.of(
				new Employee(employeeId, "Ana", "ana@example.com", BigDecimal.TEN, null, null)));
	}

	@Test
	void convertsInclusiveDatesToInstantsInTheConfiguredZone() {
		employeeExists();
		PageResult<com.frcalderon.shiftplanner.balance.domain.BalanceMovement> page = new PageResult<>(List.of(), 1, 5, 0);
		given(movements.findByEmployee(any(), any(), any(), any(), anyInt(), anyInt())).willReturn(page);

		var result = useCase().list(employeeId, BalanceMovementType.WEEK_CLOSURE, LocalDate.parse("2026-10-01"),
				LocalDate.parse("2026-10-31"), 1, 5);

		verify(movements).findByEmployee(employeeId, BalanceMovementType.WEEK_CLOSURE,
				Instant.parse("2026-09-30T22:00:00Z"), Instant.parse("2026-10-31T23:00:00Z"), 1, 5);
		assertThat(result).isSameAs(page);
	}

	@Test
	void springForwardDayIsTwentyThreeHoursLong() {
		employeeExists();

		useCase().list(employeeId, null, LocalDate.parse("2026-03-29"), LocalDate.parse("2026-03-29"), 0, 20);

		verify(movements).findByEmployee(employeeId, null, Instant.parse("2026-03-28T23:00:00Z"),
				Instant.parse("2026-03-29T22:00:00Z"), 0, 20);
	}

	@Test
	void fallBackDayIsTwentyFiveHoursLong() {
		employeeExists();

		useCase().list(employeeId, null, LocalDate.parse("2026-10-25"), LocalDate.parse("2026-10-25"), 0, 20);

		verify(movements).findByEmployee(employeeId, null, Instant.parse("2026-10-24T22:00:00Z"),
				Instant.parse("2026-10-25T23:00:00Z"), 0, 20);
	}

	@Test
	void openEndedRangesPassNulls() {
		employeeExists();

		useCase().list(employeeId, null, null, null, 0, 20);

		verify(movements).findByEmployee(employeeId, null, null, null, 0, 20);
	}

	@Test
	void fromAfterToIsRejectedWithoutQuerying() {
		assertThatThrownBy(() -> useCase().list(employeeId, null, LocalDate.parse("2026-10-02"),
				LocalDate.parse("2026-10-01"), 0, 20))
				.isInstanceOfSatisfying(InvalidBalanceMovementException.class, ex -> {
					assertThat(ex.field()).isEqualTo("from");
					assertThat(ex.code()).isEqualTo("InvalidRange");
				});

		verifyNoInteractions(employees, movements);
	}

	@Test
	void unknownEmployeeIsReported() {
		given(employees.findById(employeeId)).willReturn(Optional.empty());

		assertThatThrownBy(() -> useCase().list(employeeId, null, null, null, 0, 20))
				.isInstanceOf(EmployeeNotFoundException.class);

		verifyNoInteractions(movements);
	}

}
