package com.frcalderon.shiftplanner.planning.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.planning.application.usecase.CreateShiftUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.DeleteShiftUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.GetShiftUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.ListAssignmentShiftsUseCase;
import com.frcalderon.shiftplanner.planning.application.usecase.UpdateShiftUseCase;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.ShiftsApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ShiftCreateRequest;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ShiftList;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ShiftResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ShiftUpdateRequest;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;

@RestController
@AdminOrManager
class ShiftController implements ShiftsApi {

	private final CreateShiftUseCase createShiftUseCase;
	private final ListAssignmentShiftsUseCase listAssignmentShiftsUseCase;
	private final GetShiftUseCase getShiftUseCase;
	private final UpdateShiftUseCase updateShiftUseCase;
	private final DeleteShiftUseCase deleteShiftUseCase;
	private final ShiftRestMapper mapper;

	ShiftController(CreateShiftUseCase createShiftUseCase, ListAssignmentShiftsUseCase listAssignmentShiftsUseCase,
			GetShiftUseCase getShiftUseCase, UpdateShiftUseCase updateShiftUseCase,
			DeleteShiftUseCase deleteShiftUseCase, ShiftRestMapper mapper) {
		this.createShiftUseCase = createShiftUseCase;
		this.listAssignmentShiftsUseCase = listAssignmentShiftsUseCase;
		this.getShiftUseCase = getShiftUseCase;
		this.updateShiftUseCase = updateShiftUseCase;
		this.deleteShiftUseCase = deleteShiftUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<ShiftList> listAssignmentShifts(UUID assignmentId) {
		return ResponseEntity.ok(mapper.toList(listAssignmentShiftsUseCase.list(assignmentId)));
	}

	@Override
	public ResponseEntity<ShiftResponse> createShift(ShiftCreateRequest request) {
		var shift = createShiftUseCase.create(request.getAssignmentId(), mapper.parseDay(request.getDayOfWeek()),
				mapper.parseTime("startTime", request.getStartTime()),
				mapper.parseTime("endTime", request.getEndTime()));
		return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(shift));
	}

	@Override
	public ResponseEntity<ShiftResponse> getShift(UUID id) {
		return ResponseEntity.ok(mapper.toResponse(getShiftUseCase.get(id)));
	}

	@Override
	public ResponseEntity<ShiftResponse> updateShift(UUID id, Long ifMatch, ShiftUpdateRequest request) {
		var shift = updateShiftUseCase.update(id, ifMatch, mapper.parseDay(request.getDayOfWeek()),
				mapper.parseTime("startTime", request.getStartTime()),
				mapper.parseTime("endTime", request.getEndTime()));
		return ResponseEntity.ok(mapper.toResponse(shift));
	}

	@Override
	public ResponseEntity<Void> deleteShift(UUID id, Long ifMatch) {
		deleteShiftUseCase.delete(id, ifMatch);
		return ResponseEntity.noContent().build();
	}

}
