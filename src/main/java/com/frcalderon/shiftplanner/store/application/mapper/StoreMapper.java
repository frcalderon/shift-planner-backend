package com.frcalderon.shiftplanner.store.application.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.store.domain.Store;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface StoreMapper {

	@Mapping(target = "id", source = "current.id")
	@Mapping(target = "name", source = "name")
	@Mapping(target = "address", source = "address")
	@Mapping(target = "audit", expression = "java(toAudit(current.audit(), version))")
	Store toUpdated(Store current, String name, String address, long version);

	@Mapping(target = "audit", expression = "java(toAudit(current.audit(), version))")
	Store toDeleted(Store current, long version);

	@Mapping(target = "version", source = "version")
	Audit toAudit(Audit current, long version);

}
