package com.frcalderon.shiftplanner.employee.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeEmailTakenException;
import com.frcalderon.shiftplanner.employee.domain.exception.InvalidEmployeeException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;

@ExtendWith(MockitoExtension.class)
class CreateEmployeeUseCaseTest {

	@Mock
	private EmployeeRepository employees;

	@Test
	void savesANewEmployeeWithoutIdNorAudit() {
		given(employees.existsByEmail("ana@example.com", null)).willReturn(false);
		given(employees.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		Employee created = new CreateEmployeeUseCase(employees).create("Ana", "ana@example.com", new BigDecimal("40"));

		Employee expected = new Employee(null, "Ana", "ana@example.com", new BigDecimal("40.00"), null, null);
		assertThat(created).isEqualTo(expected);
		verify(employees).save(expected);
	}

	@Test
	void takenEmailIsReportedWithoutSaving() {
		given(employees.existsByEmail("ANA@example.com", null)).willReturn(true);

		assertThatThrownBy(() -> new CreateEmployeeUseCase(employees).create("Ana", "ANA@example.com", BigDecimal.TEN))
				.isInstanceOfSatisfying(EmployeeEmailTakenException.class, ex -> {
					assertThat(ex.code()).isEqualTo("EMPLOYEE_EMAIL_TAKEN");
					assertThat(ex.properties()).containsEntry("email", "ANA@example.com");
				});
		verify(employees, never()).save(any());
	}

	@Test
	void invalidContentIsRejectedBeforeCheckingTheEmail() {
		assertThatThrownBy(() -> new CreateEmployeeUseCase(employees).create(" ", "ana@example.com", BigDecimal.TEN))
				.isInstanceOf(InvalidEmployeeException.class);
		verify(employees, never()).existsByEmail(any(), any());
		verify(employees, never()).save(any());
	}

}
