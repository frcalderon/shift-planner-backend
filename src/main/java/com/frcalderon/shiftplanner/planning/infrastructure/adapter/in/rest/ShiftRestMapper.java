package com.frcalderon.shiftplanner.planning.infrastructure.adapter.in.rest;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.exception.InvalidShiftException;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ShiftList;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ShiftResponse;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface ShiftRestMapper {

	DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

	@Mapping(target = "dayOfWeek", expression = "java(shift.day().getValue())")
	@Mapping(target = "version", source = "audit.version")
	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	ShiftResponse toResponse(Shift shift);

	default ShiftList toList(List<Shift> shifts) {
		return new ShiftList(shifts.stream().map(this::toResponse).toList());
	}

	default String format(LocalTime time) {
		return time == null ? null : TIME.format(time);
	}

	default OffsetDateTime toOffset(Instant instant) {
		return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
	}

	default DayOfWeek parseDay(Integer value) {
		if (value == null) {
			return null;
		}
		try {
			return DayOfWeek.of(value);
		}
		catch (DateTimeException ex) {
			throw new InvalidShiftException("dayOfWeek", "Range", "dayOfWeek must be between 1 and 7");
		}
	}

	default LocalTime parseTime(String field, String value) {
		if (value == null) {
			return null;
		}
		try {
			return LocalTime.parse(value, TIME);
		}
		catch (DateTimeParseException ex) {
			throw new InvalidShiftException(field, "InvalidTimeFormat", field + " must be a time as HH:mm");
		}
	}

}
