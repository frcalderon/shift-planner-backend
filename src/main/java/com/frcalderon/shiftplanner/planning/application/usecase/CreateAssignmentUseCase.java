package com.frcalderon.shiftplanner.planning.application.usecase;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.employee.application.usecase.GetEmployeeUseCase;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.EmployeeAlreadyAssignedException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;

@Service
@Transactional
public class CreateAssignmentUseCase {

	private final GetStoreUseCase getStore;
	private final GetEmployeeUseCase getEmployee;
	private final WeeklyAssignmentRepository assignments;
	private final WeekLockGuard weekLock;

	public CreateAssignmentUseCase(GetStoreUseCase getStore, GetEmployeeUseCase getEmployee,
			WeeklyAssignmentRepository assignments, WeekLockGuard weekLock) {
		this.getStore = getStore;
		this.getEmployee = getEmployee;
		this.assignments = assignments;
		this.weekLock = weekLock;
	}

	public WeeklyAssignment create(UUID storeId, IsoWeek week, UUID employeeId, BigDecimal contractedHours) {
		getStore.get(storeId);
		var employee = getEmployee.get(employeeId);
		var hours = contractedHours != null ? contractedHours : employee.defaultContractedHours();
		var assignment = new WeeklyAssignment(null, storeId, employeeId, week, hours, null);
		weekLock.ensureOpen(storeId, week);
		if (assignments.existsByStoreAndEmployeeAndWeek(storeId, employeeId, week)) {
			throw new EmployeeAlreadyAssignedException(employeeId);
		}
		return assignments.save(assignment);
	}

}
