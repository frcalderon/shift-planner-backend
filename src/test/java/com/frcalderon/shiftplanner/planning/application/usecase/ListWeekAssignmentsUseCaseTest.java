package com.frcalderon.shiftplanner.planning.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@ExtendWith(MockitoExtension.class)
class ListWeekAssignmentsUseCaseTest {

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private ListEmployeesByIdUseCase listEmployees;

	@Mock
	private WeeklyAssignmentRepository assignments;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	private ListWeekAssignmentsUseCase useCase() {
		return new ListWeekAssignmentsUseCase(getStore, listEmployees, assignments);
	}

	private Employee employee(String name) {
		return new Employee(UUID.randomUUID(), name, name + "@example.com", BigDecimal.TEN, BigDecimal.ZERO, null);
	}

	private WeeklyAssignment assignment(UUID id, Employee employee) {
		return new WeeklyAssignment(id, storeId, employee.id(), week, BigDecimal.TEN, null);
	}

	@Test
	void ordersByEmployeeNameThenByIdResolvingNamesInOneCall() {
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		var zoe = employee("Zoe");
		var ana = employee("Ana");
		var zoeAssignment = assignment(UUID.randomUUID(), zoe);
		var anaAssignment = assignment(UUID.randomUUID(), ana);
		given(assignments.findByStoreAndWeek(storeId, week)).willReturn(List.of(zoeAssignment, anaAssignment));
		given(listEmployees.list(List.of(zoe.id(), ana.id()))).willReturn(List.of(zoe, ana));

		var result = useCase().list(storeId, week);

		assertThat(result).extracting(ListWeekAssignmentsUseCase.Item::employeeName).containsExactly("Ana", "Zoe");
		assertThat(result.get(0).assignment()).isEqualTo(anaAssignment);
		verify(listEmployees).list(List.of(zoe.id(), ana.id()));
	}

	@Test
	void emptyWeekReturnsAnEmptyList() {
		given(getStore.get(storeId)).willReturn(new Store(storeId, "Centro", null, null));
		given(assignments.findByStoreAndWeek(storeId, week)).willReturn(List.of());
		given(listEmployees.list(List.of())).willReturn(List.of());

		assertThat(useCase().list(storeId, week)).isEmpty();
	}

	@Test
	void unknownStoreIsReported() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase().list(storeId, week)).isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(assignments, listEmployees);
	}

}
