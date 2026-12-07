package com.frcalderon.shiftplanner.employee.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@ExtendWith(MockitoExtension.class)
class GetEmployeeUseCaseTest {

	@Mock
	private EmployeeRepository employees;

	@Test
	void returnsTheEmployee() {
		Employee employee = new Employee(UUID.randomUUID(), "Ana", "ana@example.com", BigDecimal.TEN, null, null);
		given(employees.findById(employee.id())).willReturn(Optional.of(employee));

		assertThat(new GetEmployeeUseCase(employees).get(employee.id())).isEqualTo(employee);
	}

	@Test
	void missingEmployeeIsReported() {
		UUID id = UUID.randomUUID();
		given(employees.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> new GetEmployeeUseCase(employees).get(id))
				.isInstanceOf(EmployeeNotFoundException.class)
				.hasMessage("Employee not found: " + id);
	}

}
