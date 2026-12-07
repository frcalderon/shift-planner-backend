package com.frcalderon.shiftplanner.balance.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase.Result;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.repository.BalanceMovementRepository;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@ExtendWith(MockitoExtension.class)
class ApplyBalanceMovementUseCaseTest {

	@Mock
	private EmployeeRepository employees;

	@Mock
	private BalanceMovementRepository movements;

	private final UUID employeeId = UUID.randomUUID();

	private final BalanceMovement movement = new BalanceMovement(null, employeeId, new BigDecimal("1.5"),
			BalanceMovementType.MANUAL_ADJUSTMENT, "Correction", null, null, null, null, null);

	@Test
	void checksTheEmployeeSavesTheMovementAndAddsToTheBalanceInThatOrder() {
		BalanceMovement saved = new BalanceMovement(UUID.randomUUID(), employeeId, new BigDecimal("1.5"),
				BalanceMovementType.MANUAL_ADJUSTMENT, "Correction", null, null, null, Instant.now(), "system");
		given(employees.findById(employeeId)).willReturn(Optional.of(
				new Employee(employeeId, "Ana", "ana@example.com", BigDecimal.TEN, null, null)));
		given(movements.save(movement)).willReturn(saved);
		given(employees.addToBalance(employeeId, new BigDecimal("1.50"))).willReturn(new BigDecimal("4.00"));

		Result result = new ApplyBalanceMovementUseCase(employees, movements).apply(movement);

		assertThat(result).isEqualTo(new Result(saved, new BigDecimal("4.00")));
		var order = inOrder(employees, movements);
		order.verify(employees).findById(employeeId);
		order.verify(movements).save(movement);
		order.verify(employees).addToBalance(employeeId, new BigDecimal("1.50"));
	}

	@Test
	void unknownEmployeeIsReportedWithoutSavingNorUpdatingTheBalance() {
		given(employees.findById(employeeId)).willReturn(Optional.empty());

		assertThatThrownBy(() -> new ApplyBalanceMovementUseCase(employees, movements).apply(movement))
				.isInstanceOf(EmployeeNotFoundException.class);

		verifyNoInteractions(movements);
		verify(employees).findById(employeeId);
		verifyNoMoreInteractions(employees);
	}

}
