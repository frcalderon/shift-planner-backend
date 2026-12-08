package com.frcalderon.shiftplanner.week.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.WeeksApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekClosureResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekOverviewResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekPublicationResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOnly;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;
import com.frcalderon.shiftplanner.week.application.usecase.CloseWeekUseCase;
import com.frcalderon.shiftplanner.week.application.usecase.GetWeekOverviewUseCase;
import com.frcalderon.shiftplanner.week.application.usecase.PublishWeekUseCase;

@RestController
@AdminOrManager
class WeekController implements WeeksApi {

	private final GetWeekOverviewUseCase getWeekOverviewUseCase;
	private final CloseWeekUseCase closeWeekUseCase;
	private final PublishWeekUseCase publishWeekUseCase;
	private final WeekRestMapper mapper;

	WeekController(GetWeekOverviewUseCase getWeekOverviewUseCase, CloseWeekUseCase closeWeekUseCase,
			PublishWeekUseCase publishWeekUseCase, WeekRestMapper mapper) {
		this.getWeekOverviewUseCase = getWeekOverviewUseCase;
		this.closeWeekUseCase = closeWeekUseCase;
		this.publishWeekUseCase = publishWeekUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<WeekOverviewResponse> getWeekOverview(UUID storeId, Integer year, Integer week) {
		return ResponseEntity.ok(mapper.toResponse(getWeekOverviewUseCase.get(storeId, new IsoWeek(year, week))));
	}

	@Override
	@AdminOnly
	public ResponseEntity<WeekClosureResponse> closeWeek(UUID storeId, Integer year, Integer week) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(mapper.toResponse(closeWeekUseCase.close(storeId, new IsoWeek(year, week))));
	}

	@Override
	public ResponseEntity<WeekPublicationResponse> publishWeek(UUID storeId, Integer year, Integer week) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(mapper.toResponse(publishWeekUseCase.publish(storeId, new IsoWeek(year, week))));
	}

}
