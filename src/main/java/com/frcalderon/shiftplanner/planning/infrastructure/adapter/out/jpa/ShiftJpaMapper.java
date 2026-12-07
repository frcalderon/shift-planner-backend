package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.time.DayOfWeek;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.shared.domain.Audit;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR, imports = DayOfWeek.class)
interface ShiftJpaMapper {

	@Mapping(target = "day", expression = "java(DayOfWeek.of(entity.getDayOfWeek()))")
	@Mapping(target = "audit", source = "entity")
	Shift toDomain(ShiftJpaEntity entity);

	Audit toAudit(ShiftJpaEntity entity);

	@Mapping(target = "dayOfWeek", expression = "java((short) shift.day().getValue())")
	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	@Mapping(target = "version", source = "audit.version")
	ShiftJpaEntity toEntity(Shift shift);

}
