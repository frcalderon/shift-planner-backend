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

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.BalanceMovementResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.DayTotal;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EffectiveScheduleResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.RemovedEmployee;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ShiftResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekAssignmentOverview;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekClosureResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekOverviewResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekPublicationResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekTotals;
import com.frcalderon.shiftplanner.week.domain.WeekClosureResult;
import com.frcalderon.shiftplanner.week.domain.WeekOverview;
import com.frcalderon.shiftplanner.week.domain.WeekPublicationResult;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface WeekRestMapper {

	DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

	@Mapping(target = "year", source = "week.year")
	@Mapping(target = "week", source = "week.week")
	@Mapping(target = "startDate", expression = "java(overview.week().monday())")
	@Mapping(target = "endDate", expression = "java(overview.week().monday().plusDays(6))")
	@Mapping(target = "closed", expression = "java(overview.closure().isPresent())")
	@Mapping(target = "closedAt", expression = "java(overview.closure().map(c -> toOffset(c.closedAt())).orElse(null))")
	@Mapping(target = "closedBy", expression = "java(overview.closure().map(c -> c.closedBy()).orElse(null))")
	@Mapping(target = "published", expression = "java(overview.publication().isPresent())")
	@Mapping(target = "publishedAt", expression = "java(overview.publication().map(p -> toOffset(p.publishedAt())).orElse(null))")
	@Mapping(target = "publishedBy", expression = "java(overview.publication().map(p -> p.publishedBy()).orElse(null))")
	WeekOverviewResponse toResponse(WeekOverview overview);

	RemovedEmployee toResponse(WeekOverview.RemovedEmployee removed);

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

	@Mapping(target = "storeId", source = "closure.storeId")
	@Mapping(target = "year", source = "closure.week.year")
	@Mapping(target = "week", source = "closure.week.week")
	@Mapping(target = "closedAt", source = "closure.closedAt")
	@Mapping(target = "closedBy", source = "closure.closedBy")
	WeekClosureResponse toResponse(WeekClosureResult result);

	@Mapping(target = "storeId", source = "publication.storeId")
	@Mapping(target = "year", source = "publication.week.year")
	@Mapping(target = "week", source = "publication.week.week")
	@Mapping(target = "publishedAt", source = "publication.publishedAt")
	@Mapping(target = "publishedBy", source = "publication.publishedBy")
	WeekPublicationResponse toResponse(WeekPublicationResult result);

	@Mapping(target = "hours", source = "hoursAmount")
	BalanceMovementResponse toResponse(BalanceMovement movement);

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
