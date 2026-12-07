package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.store.domain.Store;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface StoreJpaMapper {

	@Mapping(target = "audit", source = "entity")
	Store toDomain(StoreJpaEntity entity);

	Audit toAudit(StoreJpaEntity entity);

	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	@Mapping(target = "version", source = "audit.version")
	StoreJpaEntity toEntity(Store store);

}
