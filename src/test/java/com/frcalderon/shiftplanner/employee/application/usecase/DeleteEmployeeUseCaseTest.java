package com.frcalderon.shiftplanner.employee.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.employee.application.mapper.EmployeeMapperImpl;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;
import com.frcalderon.shiftplanner.shared.domain.Audit;

@ExtendWith(MockitoExtension.class)
class DeleteEmployeeUseCaseTest {

	@Mock
	private EmployeeRepository employees;

	private final Instant now = Instant.parse("2026-10-19T10:00:00Z");
	private final Employee existing = new Employee(UUID.randomUUID(), "Ana", "ana@example.com",
			new BigDecimal("40.00"), null, new Audit(now, "system", now, "system", 2L));

	@Test
	void deletesTheEmployeeWithTheVersionSentByTheClient() {
		given(employees.findById(existing.id())).willReturn(Optional.of(existing));

		new DeleteEmployeeUseCase(employees, new EmployeeMapperImpl()).delete(existing.id(), 5);

		verify(employees).delete(new Employee(existing.id(), "Ana", "ana@example.com", new BigDecimal("40.00"),
				null, new Audit(now, "system", now, "system", 5L)));
	}

	@Test
	void missingEmployeeIsReported() {
		UUID id = UUID.randomUUID();
		given(employees.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> new DeleteEmployeeUseCase(employees, new EmployeeMapperImpl()).delete(id, 0))
				.isInstanceOf(EmployeeNotFoundException.class);
		verify(employees, never()).delete(any());
	}

}
