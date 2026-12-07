package com.frcalderon.shiftplanner.planning.application.mapper;

import java.time.DayOfWeek;
import java.time.LocalTime;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.shared.domain.Audit;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ShiftMapper {

	@Mapping(target = "id", source = "current.id")
	@Mapping(target = "assignmentId", source = "current.assignmentId")
	@Mapping(target = "day", source = "day")
	@Mapping(target = "startTime", source = "startTime")
	@Mapping(target = "endTime", source = "endTime")
	@Mapping(target = "audit", expression = "java(toAudit(current.audit(), version))")
	Shift toUpdated(Shift current, DayOfWeek day, LocalTime startTime, LocalTime endTime, long version);

	@Mapping(target = "audit", expression = "java(toAudit(current.audit(), version))")
	Shift toDeleted(Shift current, long version);

	@Mapping(target = "version", source = "version")
	Audit toAudit(Audit current, long version);

}
