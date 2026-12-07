package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR, imports = IsoWeek.class)
interface WeekClosureJpaMapper {

	@Mapping(target = "week", expression = "java(new IsoWeek(entity.getIsoYear(), entity.getWeekNumber()))")
	WeekClosure toDomain(WeekClosureJpaEntity entity);

	@Mapping(target = "isoYear", source = "week.year")
	@Mapping(target = "weekNumber", expression = "java((short) closure.week().week())")
	WeekClosureJpaEntity toEntity(WeekClosure closure);

}
