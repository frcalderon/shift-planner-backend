package com.frcalderon.shiftplanner.employee.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.employee.application.mapper.EmployeeMapperImpl;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeEmailTakenException;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.exception.InvalidEmployeeException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;
import com.frcalderon.shiftplanner.shared.domain.Audit;

@ExtendWith(MockitoExtension.class)
class UpdateEmployeeUseCaseTest {

	@Mock
	private EmployeeRepository employees;

	private UpdateEmployeeUseCase updateEmployee;
	private final Instant now = Instant.parse("2026-10-19T10:00:00Z");
	private final Employee existing = new Employee(UUID.randomUUID(), "Ana", "ana@example.com",
			new BigDecimal("40.00"), null, new Audit(now, "system", now, "system", 3L));

	@BeforeEach
	void setUp() {
		updateEmployee = new UpdateEmployeeUseCase(employees, new EmployeeMapperImpl());
	}

	@Test
	void savesTheNewFieldsWithTheVersionSentByTheClient() {
		given(employees.findById(existing.id())).willReturn(Optional.of(existing));
		given(employees.existsByEmail("bea@example.com", existing.id())).willReturn(false);
		given(employees.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		Employee updated = updateEmployee.update(existing.id(), 2, "Bea", "bea@example.com", new BigDecimal("35.5"));

		Employee expected = new Employee(existing.id(), "Bea", "bea@example.com", new BigDecimal("35.50"),
				null, new Audit(now, "system", now, "system", 2L));
		assertThat(updated).isEqualTo(expected);
		verify(employees).save(expected);
	}

	@Test
	void keepingItsOwnEmailIsAllowed() {
		given(employees.findById(existing.id())).willReturn(Optional.of(existing));
		given(employees.existsByEmail("ANA@example.com", existing.id())).willReturn(false);
		given(employees.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		Employee updated = updateEmployee.update(existing.id(), 3, "Ana", "ANA@example.com", new BigDecimal("40"));

		assertThat(updated.email()).isEqualTo("ANA@example.com");
	}

	@Test
	void emailOfAnotherEmployeeIsReportedWithoutSaving() {
		given(employees.findById(existing.id())).willReturn(Optional.of(existing));
		given(employees.existsByEmail("bea@example.com", existing.id())).willReturn(true);

		assertThatThrownBy(() -> updateEmployee.update(existing.id(), 3, "Ana", "bea@example.com", BigDecimal.TEN))
				.isInstanceOf(EmployeeEmailTakenException.class);
		verify(employees, never()).save(any());
	}

	@Test
	void missingEmployeeIsReported() {
		UUID id = UUID.randomUUID();
		given(employees.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> updateEmployee.update(id, 0, "Bea", "bea@example.com", BigDecimal.TEN))
				.isInstanceOf(EmployeeNotFoundException.class);
		verify(employees, never()).save(any());
	}

	@Test
	void invalidContentIsRejectedBeforeSaving() {
		given(employees.findById(existing.id())).willReturn(Optional.of(existing));

		assertThatThrownBy(() -> updateEmployee.update(existing.id(), 99, " ", "bea@example.com", BigDecimal.TEN))
				.isInstanceOf(InvalidEmployeeException.class);
		verify(employees, never()).save(any());
	}

}
