package com.frcalderon.shiftplanner.store.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.PageMetadata;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.StorePage;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.StoreResponse;
import com.frcalderon.shiftplanner.store.domain.Store;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface StoreRestMapper {

	@Mapping(target = "version", source = "audit.version")
	@Mapping(target = "createdAt", source = "audit.createdAt")
	@Mapping(target = "createdBy", source = "audit.createdBy")
	@Mapping(target = "updatedAt", source = "audit.updatedAt")
	@Mapping(target = "updatedBy", source = "audit.updatedBy")
	StoreResponse toResponse(Store store);

	@Mapping(target = "page", source = "result")
	StorePage toPage(PageResult<Store> result);

	@Mapping(target = "number", source = "page")
	@Mapping(target = "totalPages", expression = "java(result.totalPages())")
	PageMetadata toMetadata(PageResult<Store> result);

	default OffsetDateTime toOffset(Instant instant) {
		return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
	}

}
