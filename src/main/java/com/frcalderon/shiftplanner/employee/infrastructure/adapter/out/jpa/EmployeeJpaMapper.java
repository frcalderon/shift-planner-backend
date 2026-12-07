package com.frcalderon.shiftplanner.employee.infrastructure.adapter.out.jpa;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.shared.domain.Audit;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface EmployeeJpaMapper {

	@Mapping(target = "audit", source = "entity")
	Employee toDomain(EmployeeJpaEntity entity);

	Audit toAudit(EmployeeJpaEntity entity);

	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	@Mapping(target = "version", source = "audit.version")
	EmployeeJpaEntity toEntity(Employee employee);

}
