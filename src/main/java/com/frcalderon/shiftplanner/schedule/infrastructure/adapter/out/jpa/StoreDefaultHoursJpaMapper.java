package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.out.jpa;

import java.time.DayOfWeek;
import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface StoreDefaultHoursJpaMapper {

	@Mapping(target = "day", source = "id.dayOfWeek")
	DayHours toDomain(StoreDefaultHoursJpaEntity entity);

	default WeeklyHours toDomain(List<StoreDefaultHoursJpaEntity> entities) {
		return new WeeklyHours(entities.stream().map(this::toDomain).toList());
	}

	default DayOfWeek toDay(short dayOfWeek) {
		return DayOfWeek.of(dayOfWeek);
	}

}
