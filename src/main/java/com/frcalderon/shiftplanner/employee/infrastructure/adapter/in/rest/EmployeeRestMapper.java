package com.frcalderon.shiftplanner.employee.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EmployeePage;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.EmployeeResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.PageMetadata;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface EmployeeRestMapper {

	@Mapping(target = "version", source = "audit.version")
	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	EmployeeResponse toResponse(Employee employee);

	@Mapping(target = "page", source = "result")
	EmployeePage toPage(PageResult<Employee> result);

	@Mapping(target = "number", source = "page")
	@Mapping(target = "totalPages", expression = "java(result.totalPages())")
	PageMetadata toMetadata(PageResult<Employee> result);

	default OffsetDateTime toOffset(Instant instant) {
		return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
	}

}
