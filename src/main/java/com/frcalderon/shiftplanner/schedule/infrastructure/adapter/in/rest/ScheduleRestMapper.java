package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.in.rest;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.exception.InvalidScheduleException;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface ScheduleRestMapper {

	DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

	com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeeklyHours toResponse(
			WeeklyHours hours);

	@Mapping(target = "dayOfWeek", expression = "java(day.day().getValue())")
	com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.DayHours toResponse(DayHours day);

	@Mapping(target = "year", source = "week.year")
	@Mapping(target = "week", source = "week.week")
	@Mapping(target = "days", source = "hours.days")
	com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeekScheduleResponse toResponse(
			IsoWeek week, WeeklyHours hours);

	@Mapping(target = "year", source = "week.year")
	@Mapping(target = "week", source = "week.week")
	@Mapping(target = "days", source = "hours.days")
	com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EffectiveScheduleResponse toResponse(
			EffectiveSchedule schedule);

	default String format(LocalTime time) {
		return time == null ? null : TIME.format(time);
	}

	default WeeklyHours toDomain(
			com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.WeeklyHours request) {
		var items = request.getDays();
		List<DayHours> days = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			var item = items.get(i);
			if (item == null) {
				throw new InvalidScheduleException("days[" + i + "]", "Required", "days[" + i + "] is required");
			}
			try {
				days.add(toDomain(item));
			}
			catch (InvalidScheduleException ex) {
				throw new InvalidScheduleException("days[" + i + "]." + ex.field(), ex.code(), ex.getMessage());
			}
		}
		return new WeeklyHours(days);
	}

	private DayHours toDomain(
			com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.DayHours item) {
		return new DayHours(DayOfWeek.of(item.getDayOfWeek()), item.getClosed(), parse("opensAt", item.getOpensAt()),
				parse("closesAt", item.getClosesAt()));
	}

	private static LocalTime parse(String field, String value) {
		if (value == null) {
			return null;
		}
		try {
			return LocalTime.parse(value, TIME);
		}
		catch (DateTimeParseException ex) {
			throw new InvalidScheduleException(field, "InvalidTimeFormat", field + " must be a time as HH:mm");
		}
	}

}
