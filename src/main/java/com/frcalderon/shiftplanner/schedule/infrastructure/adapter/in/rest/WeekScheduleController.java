package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.schedule.application.usecase.DeleteWeekScheduleUseCase;
import com.frcalderon.shiftplanner.schedule.application.usecase.GetWeekScheduleUseCase;
import com.frcalderon.shiftplanner.schedule.application.usecase.ReplaceWeekScheduleUseCase;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.WeekSchedulesApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekScheduleResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeeklyHours;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;

@RestController
@AdminOrManager
class WeekScheduleController implements WeekSchedulesApi {

	private final GetWeekScheduleUseCase getWeekScheduleUseCase;
	private final ReplaceWeekScheduleUseCase replaceWeekScheduleUseCase;
	private final DeleteWeekScheduleUseCase deleteWeekScheduleUseCase;
	private final ScheduleRestMapper mapper;

	WeekScheduleController(GetWeekScheduleUseCase getWeekScheduleUseCase,
			ReplaceWeekScheduleUseCase replaceWeekScheduleUseCase,
			DeleteWeekScheduleUseCase deleteWeekScheduleUseCase, ScheduleRestMapper mapper) {
		this.getWeekScheduleUseCase = getWeekScheduleUseCase;
		this.replaceWeekScheduleUseCase = replaceWeekScheduleUseCase;
		this.deleteWeekScheduleUseCase = deleteWeekScheduleUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<WeekScheduleResponse> getWeekSchedule(UUID storeId, Integer year, Integer week) {
		var isoWeek = new IsoWeek(year, week);
		return ResponseEntity.ok(mapper.toResponse(isoWeek, getWeekScheduleUseCase.get(storeId, isoWeek)));
	}

	@Override
	public ResponseEntity<WeekScheduleResponse> replaceWeekSchedule(UUID storeId, Integer year, Integer week,
			WeeklyHours weeklyHours) {
		var isoWeek = new IsoWeek(year, week);
		var hours = replaceWeekScheduleUseCase.replace(storeId, isoWeek, mapper.toDomain(weeklyHours));
		return ResponseEntity.ok(mapper.toResponse(isoWeek, hours));
	}

	@Override
	public ResponseEntity<Void> deleteWeekSchedule(UUID storeId, Integer year, Integer week) {
		deleteWeekScheduleUseCase.delete(storeId, new IsoWeek(year, week));
		return ResponseEntity.noContent().build();
	}

}
