package com.frcalderon.shiftplanner.employee.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.employee.application.usecase.CreateEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.application.usecase.DeleteEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.application.usecase.GetEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesUseCase;
import com.frcalderon.shiftplanner.employee.application.usecase.UpdateEmployeeUseCase;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.EmployeesApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EmployeePage;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EmployeeRequest;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EmployeeResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOnly;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;

@RestController
@AdminOrManager
class EmployeeController implements EmployeesApi {

	private final CreateEmployeeUseCase createEmployeeUseCase;
	private final GetEmployeeUseCase getEmployeeUseCase;
	private final ListEmployeesUseCase listEmployeesUseCase;
	private final UpdateEmployeeUseCase updateEmployeeUseCase;
	private final DeleteEmployeeUseCase deleteEmployeeUseCase;
	private final EmployeeRestMapper mapper;

	EmployeeController(CreateEmployeeUseCase createEmployeeUseCase, GetEmployeeUseCase getEmployeeUseCase,
			ListEmployeesUseCase listEmployeesUseCase, UpdateEmployeeUseCase updateEmployeeUseCase,
			DeleteEmployeeUseCase deleteEmployeeUseCase, EmployeeRestMapper mapper) {
		this.createEmployeeUseCase = createEmployeeUseCase;
		this.getEmployeeUseCase = getEmployeeUseCase;
		this.listEmployeesUseCase = listEmployeesUseCase;
		this.updateEmployeeUseCase = updateEmployeeUseCase;
		this.deleteEmployeeUseCase = deleteEmployeeUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<EmployeePage> listEmployees(Integer page, Integer size) {
		return ResponseEntity.ok(mapper.toPage(listEmployeesUseCase.list(page, size)));
	}

	@Override
	@AdminOnly
	public ResponseEntity<EmployeeResponse> createEmployee(EmployeeRequest request) {
		var employee = createEmployeeUseCase.create(request.getName(), request.getEmail(),
				request.getDefaultContractedHours());
		return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(employee));
	}

	@Override
	public ResponseEntity<EmployeeResponse> getEmployee(UUID id) {
		return ResponseEntity.ok(mapper.toResponse(getEmployeeUseCase.get(id)));
	}

	@Override
	@AdminOnly
	public ResponseEntity<EmployeeResponse> updateEmployee(UUID id, Long ifMatch, EmployeeRequest request) {
		var employee = updateEmployeeUseCase.update(id, ifMatch, request.getName(), request.getEmail(),
				request.getDefaultContractedHours());
		return ResponseEntity.ok(mapper.toResponse(employee));
	}

	@Override
	@AdminOnly
	public ResponseEntity<Void> deleteEmployee(UUID id, Long ifMatch) {
		deleteEmployeeUseCase.delete(id, ifMatch);
		return ResponseEntity.noContent().build();
	}

}
