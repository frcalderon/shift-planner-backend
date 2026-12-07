package com.frcalderon.shiftplanner.planning.application.mapper;

import java.math.BigDecimal;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.domain.Audit;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface WeeklyAssignmentMapper {

	@Mapping(target = "id", source = "current.id")
	@Mapping(target = "storeId", source = "current.storeId")
	@Mapping(target = "employeeId", source = "current.employeeId")
	@Mapping(target = "week", source = "current.week")
	@Mapping(target = "contractedHours", source = "contractedHours")
	@Mapping(target = "audit", expression = "java(toAudit(current.audit(), version))")
	WeeklyAssignment toUpdated(WeeklyAssignment current, BigDecimal contractedHours, long version);

	@Mapping(target = "audit", expression = "java(toAudit(current.audit(), version))")
	WeeklyAssignment toDeleted(WeeklyAssignment current, long version);

	@Mapping(target = "version", source = "version")
	Audit toAudit(Audit current, long version);

}
