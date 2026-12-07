package com.frcalderon.shiftplanner.employee.application.mapper;

import java.math.BigDecimal;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.shared.domain.Audit;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface EmployeeMapper {

	@Mapping(target = "id", source = "current.id")
	@Mapping(target = "name", source = "name")
	@Mapping(target = "email", source = "email")
	@Mapping(target = "defaultContractedHours", source = "defaultContractedHours")
	@Mapping(target = "currentBalance", source = "current.currentBalance")
	@Mapping(target = "audit", expression = "java(toAudit(current.audit(), version))")
	Employee toUpdated(Employee current, String name, String email, BigDecimal defaultContractedHours, long version);

	@Mapping(target = "audit", expression = "java(toAudit(current.audit(), version))")
	Employee toDeleted(Employee current, long version);

	@Mapping(target = "version", source = "version")
	Audit toAudit(Audit current, long version);

}
