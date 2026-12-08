package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import java.util.Collection;
import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;

final class StoreSpecifications {

	private StoreSpecifications() {
	}

	static Specification<StoreJpaEntity> idIn(Collection<UUID> ids) {
		return (root, query, cb) -> root.get("id").in(ids);
	}

	static Specification<StoreJpaEntity> orderedByNameAndId() {
		return (root, query, cb) -> {
			query.orderBy(cb.asc(root.get("name")), cb.asc(root.get("id")));
			return null;
		};
	}

}
