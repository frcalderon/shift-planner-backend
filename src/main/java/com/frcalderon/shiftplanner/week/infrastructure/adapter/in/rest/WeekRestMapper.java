package com.frcalderon.shiftplanner.week.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.DayTotal;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EffectiveScheduleResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ShiftResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekAssignmentOverview;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekOverviewResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekTotals;
import com.frcalderon.shiftplanner.week.domain.WeekOverview;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface WeekRestMapper {

	DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

	@Mapping(target = "year", source = "week.year")
	@Mapping(target = "week", source = "week.week")
	@Mapping(target = "startDate", expression = "java(overview.week().monday())")
	@Mapping(target = "endDate", expression = "java(overview.week().monday().plusDays(6))")
	@Mapping(target = "closed", constant = "false")
	@Mapping(target = "closedAt", expression = "java(null)")
	@Mapping(target = "closedBy", expression = "java(null)")
	WeekOverviewResponse toResponse(WeekOverview overview);

	@Mapping(target = "year", source = "week.year")
	@Mapping(target = "week", source = "week.week")
	@Mapping(target = "days", source = "hours.days")
	EffectiveScheduleResponse toResponse(EffectiveSchedule schedule);

	@Mapping(target = "dayOfWeek", expression = "java(day.day().getValue())")
	com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.DayHours toResponse(DayHours day);

	@Mapping(target = "id", source = "assignment.id")
	@Mapping(target = "employeeId", source = "assignment.employeeId")
	@Mapping(target = "contractedHours", source = "hours.contractedHours")
	@Mapping(target = "plannedHours", source = "hours.plannedHours")
	@Mapping(target = "difference", expression = "java(item.hours().difference())")
	@Mapping(target = "version", source = "assignment.audit.version")
	WeekAssignmentOverview toResponse(WeekOverview.AssignmentOverview item);

	WeekTotals toResponse(WeekOverview.Totals totals);

	@Mapping(target = "dayOfWeek", expression = "java(total.day().getValue())")
	DayTotal toResponse(WeekOverview.DayTotal total);

	@Mapping(target = "dayOfWeek", expression = "java(shift.day().getValue())")
	@Mapping(target = "version", source = "audit.version")
	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	ShiftResponse toResponse(Shift shift);

	default String format(LocalTime time) {
		return time == null ? null : TIME.format(time);
	}

	default OffsetDateTime toOffset(Instant instant) {
		return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
	}

}
