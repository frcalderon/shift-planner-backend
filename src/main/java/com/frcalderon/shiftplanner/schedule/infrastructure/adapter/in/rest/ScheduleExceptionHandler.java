package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.in.rest;

import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.ApiExceptionHandler;

@Order(ApiExceptionHandler.CONTEXT_ORDER)
@RestControllerAdvice(assignableTypes = { DefaultHoursController.class, WeekScheduleController.class,
		EffectiveScheduleController.class })
class ScheduleExceptionHandler extends ApiExceptionHandler {

}
