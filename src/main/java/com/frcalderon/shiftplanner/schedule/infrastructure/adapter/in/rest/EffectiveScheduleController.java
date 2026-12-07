package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.schedule.application.usecase.GetEffectiveScheduleUseCase;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.EffectiveScheduleApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EffectiveScheduleResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;

@RestController
@AdminOrManager
class EffectiveScheduleController implements EffectiveScheduleApi {

	private final GetEffectiveScheduleUseCase getEffectiveScheduleUseCase;
	private final ScheduleRestMapper mapper;

	EffectiveScheduleController(GetEffectiveScheduleUseCase getEffectiveScheduleUseCase, ScheduleRestMapper mapper) {
		this.getEffectiveScheduleUseCase = getEffectiveScheduleUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<EffectiveScheduleResponse> getEffectiveSchedule(UUID storeId, Integer year, Integer week) {
		var schedule = getEffectiveScheduleUseCase.get(storeId, new IsoWeek(year, week));
		return ResponseEntity.ok(mapper.toResponse(schedule));
	}

}
