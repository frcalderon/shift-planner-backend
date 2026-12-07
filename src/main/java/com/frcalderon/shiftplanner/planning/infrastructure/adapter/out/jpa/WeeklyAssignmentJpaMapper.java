package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR, imports = IsoWeek.class)
interface WeeklyAssignmentJpaMapper {

	@Mapping(target = "week", expression = "java(new IsoWeek(entity.getIsoYear(), entity.getWeekNumber()))")
	@Mapping(target = "audit", source = "entity")
	WeeklyAssignment toDomain(WeeklyAssignmentJpaEntity entity);

	Audit toAudit(WeeklyAssignmentJpaEntity entity);

	@Mapping(target = "isoYear", source = "week.year")
	@Mapping(target = "weekNumber", expression = "java((short) assignment.week().week())")
	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	@Mapping(target = "version", source = "audit.version")
	WeeklyAssignmentJpaEntity toEntity(WeeklyAssignment assignment);

}
