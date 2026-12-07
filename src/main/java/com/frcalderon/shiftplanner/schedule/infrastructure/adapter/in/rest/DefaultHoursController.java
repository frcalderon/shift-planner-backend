package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.schedule.application.usecase.GetDefaultHoursUseCase;
import com.frcalderon.shiftplanner.schedule.application.usecase.ReplaceDefaultHoursUseCase;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.DefaultHoursApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeeklyHours;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;

@RestController
@AdminOrManager
class DefaultHoursController implements DefaultHoursApi {

	private final GetDefaultHoursUseCase getDefaultHoursUseCase;
	private final ReplaceDefaultHoursUseCase replaceDefaultHoursUseCase;
	private final ScheduleRestMapper mapper;

	DefaultHoursController(GetDefaultHoursUseCase getDefaultHoursUseCase,
			ReplaceDefaultHoursUseCase replaceDefaultHoursUseCase, ScheduleRestMapper mapper) {
		this.getDefaultHoursUseCase = getDefaultHoursUseCase;
		this.replaceDefaultHoursUseCase = replaceDefaultHoursUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<WeeklyHours> getDefaultHours(UUID storeId) {
		return ResponseEntity.ok(mapper.toResponse(getDefaultHoursUseCase.get(storeId)));
	}

	@Override
	public ResponseEntity<WeeklyHours> replaceDefaultHours(UUID storeId, WeeklyHours weeklyHours) {
		var hours = replaceDefaultHoursUseCase.replace(storeId, mapper.toDomain(weeklyHours));
		return ResponseEntity.ok(mapper.toResponse(hours));
	}

}
