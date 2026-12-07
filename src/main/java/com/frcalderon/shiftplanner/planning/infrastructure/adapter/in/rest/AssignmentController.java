package com.frcalderon.shiftplanner.planning.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.planning.application.usecase.CreateAssignmentUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.DeleteAssignmentUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.GetAssignmentHoursUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.ListWeekAssignmentsUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.UpdateAssignmentUseCase;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.AssignmentsApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentHours;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentList;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentRequest;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentUpdateRequest;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;

@RestController
@AdminOrManager
class AssignmentController implements AssignmentsApi {

	private final CreateAssignmentUseCase createAssignmentUseCase;
	private final ListWeekAssignmentsUseCase listWeekAssignmentsUseCase;
	private final UpdateAssignmentUseCase updateAssignmentUseCase;
	private final DeleteAssignmentUseCase deleteAssignmentUseCase;
	private final GetAssignmentHoursUseCase getAssignmentHoursUseCase;
	private final PlanningRestMapper mapper;

	AssignmentController(CreateAssignmentUseCase createAssignmentUseCase,
			ListWeekAssignmentsUseCase listWeekAssignmentsUseCase, UpdateAssignmentUseCase updateAssignmentUseCase,
			DeleteAssignmentUseCase deleteAssignmentUseCase, GetAssignmentHoursUseCase getAssignmentHoursUseCase,
			PlanningRestMapper mapper) {
		this.createAssignmentUseCase = createAssignmentUseCase;
		this.listWeekAssignmentsUseCase = listWeekAssignmentsUseCase;
		this.updateAssignmentUseCase = updateAssignmentUseCase;
		this.deleteAssignmentUseCase = deleteAssignmentUseCase;
		this.getAssignmentHoursUseCase = getAssignmentHoursUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<AssignmentList> listWeekAssignments(UUID storeId, Integer year, Integer week) {
		var isoWeek = new IsoWeek(year, week);
		return ResponseEntity.ok(mapper.toList(listWeekAssignmentsUseCase.list(storeId, isoWeek)));
	}

	@Override
	public ResponseEntity<AssignmentResponse> createAssignment(UUID storeId, Integer year, Integer week,
			AssignmentRequest request) {
		var isoWeek = new IsoWeek(year, week);
		var assignment = createAssignmentUseCase.create(storeId, isoWeek, request.getEmployeeId(),
				request.getContractedHours());
		return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(assignment));
	}

	@Override
	public ResponseEntity<AssignmentResponse> updateAssignment(UUID id, Long ifMatch,
			AssignmentUpdateRequest request) {
		var assignment = updateAssignmentUseCase.update(id, ifMatch, request.getContractedHours());
		return ResponseEntity.ok(mapper.toResponse(assignment));
	}

	@Override
	public ResponseEntity<Void> deleteAssignment(UUID id, Long ifMatch) {
		deleteAssignmentUseCase.delete(id, ifMatch);
		return ResponseEntity.noContent().build();
	}

	@Override
	public ResponseEntity<AssignmentHours> getAssignmentHours(UUID assignmentId) {
		return ResponseEntity.ok(mapper.toHoursResponse(getAssignmentHoursUseCase.get(assignmentId)));
	}

}
