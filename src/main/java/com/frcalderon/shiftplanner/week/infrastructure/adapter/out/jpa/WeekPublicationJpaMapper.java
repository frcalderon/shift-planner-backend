package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;
import com.frcalderon.shiftplanner.week.domain.WeekPublication;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR,
		imports = { IsoWeek.class, PublishedShiftsCodec.class })
interface WeekPublicationJpaMapper {

	@Mapping(target = "week", expression = "java(new IsoWeek(entity.getIsoYear(), entity.getWeekNumber()))")
	WeekPublication toDomain(WeekPublicationJpaEntity entity);

	@Mapping(target = "shifts", expression = "java(PublishedShiftsCodec.decode(embeddable.getShifts()))")
	PublishedEmployee toDomain(PublishedEmployeeEmbeddable embeddable);

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "isoYear", source = "week.year")
	@Mapping(target = "weekNumber", expression = "java((short) publication.week().week())")
	void update(@MappingTarget WeekPublicationJpaEntity entity, WeekPublication publication);

	@Mapping(target = "shifts", expression = "java(PublishedShiftsCodec.encode(employee.shifts()))")
	PublishedEmployeeEmbeddable toEmbeddable(PublishedEmployee employee);

}
