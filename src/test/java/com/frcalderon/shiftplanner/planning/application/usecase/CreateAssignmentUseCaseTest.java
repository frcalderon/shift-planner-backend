package com.frcalderon.shiftplanner.planning.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.employee.application.usecase.GetEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.EmployeeAlreadyAssignedException;
import com.frcalderon.shiftplanner.planning.domain.exception.InvalidAssignmentException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@ExtendWith(MockitoExtension.class)
class CreateAssignmentUseCaseTest {

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private GetEmployeeUseCase getEmployee;

	@Mock
	private WeeklyAssignmentRepository assignments;

	@Mock
	private WeekLockGuard weekLock;

	private final UUID storeId = UUID.randomUUID();
	private final UUID employeeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);
	private final Employee employee = new Employee(employeeId, "Ana", "ana@example.com", new BigDecimal("37.50"), BigDecimal.ZERO, null);

	private CreateAssignmentUseCase useCase() {
		return new CreateAssignmentUseCase(getStore, getEmployee, assignments, weekLock);
	}

	private void storeAndEmployeeExist() {
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(getEmployee.get(employeeId)).willReturn(employee);
	}

	@Test
	void closedWeekIsRejectedBeforeTheDuplicateCheckAndTheSave() {
		storeAndEmployeeExist();
		doThrow(new WeekClosedException(storeId, week)).when(weekLock).ensureOpen(storeId, week);

		assertThatThrownBy(() -> useCase().create(storeId, week, employeeId, null))
				.isInstanceOf(WeekClosedException.class);
		verifyNoInteractions(assignments);
	}

	@Test
	void defaultsTheContractedHoursToTheEmployeeDefault() {
		storeAndEmployeeExist();
		given(assignments.existsByStoreAndEmployeeAndWeek(storeId, employeeId, week)).willReturn(false);
		given(assignments.save(any())).willAnswer(i -> i.getArgument(0));

		useCase().create(storeId, week, employeeId, null);

		var captor = ArgumentCaptor.forClass(WeeklyAssignment.class);
		verify(assignments).save(captor.capture());
		assertThat(captor.getValue()).isEqualTo(new WeeklyAssignment(null, storeId, employeeId, week,
				new BigDecimal("37.50"), null));
	}

	@Test
	void usesTheExplicitContractedHours() {
		storeAndEmployeeExist();
		given(assignments.existsByStoreAndEmployeeAndWeek(storeId, employeeId, week)).willReturn(false);
		given(assignments.save(any())).willAnswer(i -> i.getArgument(0));

		var created = useCase().create(storeId, week, employeeId, new BigDecimal("20"));

		assertThat(created.contractedHours()).isEqualTo(new BigDecimal("20.00"));
	}

	@Test
	void rejectsAnEmployeeAlreadyAssignedThatWeek() {
		storeAndEmployeeExist();
		given(assignments.existsByStoreAndEmployeeAndWeek(storeId, employeeId, week)).willReturn(true);

		assertThatThrownBy(() -> useCase().create(storeId, week, employeeId, null))
				.isInstanceOfSatisfying(EmployeeAlreadyAssignedException.class, ex -> {
					assertThat(ex.code()).isEqualTo("EMPLOYEE_ALREADY_ASSIGNED");
					assertThat(ex.properties()).containsEntry("employeeId", employeeId);
				});
		verify(assignments, never()).save(any());
	}

	@Test
	void rejectsInvalidExplicitHours() {
		storeAndEmployeeExist();

		assertThatThrownBy(() -> useCase().create(storeId, week, employeeId, new BigDecimal("169")))
				.isInstanceOf(InvalidAssignmentException.class);
		verify(assignments, never()).save(any());
	}

	@Test
	void unknownStoreIsReported() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase().create(storeId, week, employeeId, null))
				.isInstanceOf(StoreNotFoundException.class);
		verify(assignments, never()).save(any());
	}

	@Test
	void unknownEmployeeIsReported() {
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(getEmployee.get(employeeId)).willThrow(new EmployeeNotFoundException(employeeId));

		assertThatThrownBy(() -> useCase().create(storeId, week, employeeId, null))
				.isInstanceOf(EmployeeNotFoundException.class);
		verify(assignments, never()).save(any());
	}

}
