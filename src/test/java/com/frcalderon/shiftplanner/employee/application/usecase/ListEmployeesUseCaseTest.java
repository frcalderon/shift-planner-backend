package com.frcalderon.shiftplanner.employee.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

@ExtendWith(MockitoExtension.class)
class ListEmployeesUseCaseTest {

	@Mock
	private EmployeeRepository employees;

	@Test
	void delegatesThePagination() {
		PageResult<Employee> page = new PageResult<>(
				List.of(new Employee(null, "Ana", "ana@example.com", BigDecimal.TEN, null, null)), 1, 2, 3);
		given(employees.findAll(1, 2)).willReturn(page);

		assertThat(new ListEmployeesUseCase(employees).list(1, 2)).isEqualTo(page);
	}

}
