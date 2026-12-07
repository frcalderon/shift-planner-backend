package com.frcalderon.shiftplanner.planning.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.planning.application.usecase.ListWeekAssignmentsUseCase;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentHours;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentList;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentListItem;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.AssignmentResponse;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface PlanningRestMapper {

	@Mapping(target = "year", source = "week.year")
	@Mapping(target = "week", source = "week.week")
	@Mapping(target = "version", source = "audit.version")
	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	AssignmentResponse toResponse(WeeklyAssignment assignment);

	@Mapping(target = "id", source = "assignment.id")
	@Mapping(target = "storeId", source = "assignment.storeId")
	@Mapping(target = "employeeId", source = "assignment.employeeId")
	@Mapping(target = "employeeName", source = "employeeName")
	@Mapping(target = "year", source = "assignment.week.year")
	@Mapping(target = "week", source = "assignment.week.week")
	@Mapping(target = "contractedHours", source = "assignment.contractedHours")
	@Mapping(target = "version", source = "assignment.audit.version")
	AssignmentListItem toItem(ListWeekAssignmentsUseCase.Item item);

	@Mapping(target = "difference", expression = "java(hours.difference())")
	AssignmentHours toHoursResponse(com.frcalderon.shiftplanner.planning.domain.AssignmentHours hours);

	default AssignmentList toList(List<ListWeekAssignmentsUseCase.Item> items) {
		return new AssignmentList(items.stream().map(this::toItem).toList());
	}

	default OffsetDateTime toOffset(Instant instant) {
		return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
	}

}
