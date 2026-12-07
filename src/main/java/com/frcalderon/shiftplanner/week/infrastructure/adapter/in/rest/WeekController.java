package com.frcalderon.shiftplanner.week.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.WeeksApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekOverviewResponse;
import com.frcalderon.shiftplanner.week.application.usecase.GetWeekOverviewUseCase;

@RestController
class WeekController implements WeeksApi {

	private final GetWeekOverviewUseCase getWeekOverviewUseCase;
	private final WeekRestMapper mapper;

	WeekController(GetWeekOverviewUseCase getWeekOverviewUseCase, WeekRestMapper mapper) {
		this.getWeekOverviewUseCase = getWeekOverviewUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<WeekOverviewResponse> getWeekOverview(UUID storeId, Integer year, Integer week) {
		return ResponseEntity.ok(mapper.toResponse(getWeekOverviewUseCase.get(storeId, new IsoWeek(year, week))));
	}

}
