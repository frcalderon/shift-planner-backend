package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import org.springframework.data.jpa.domain.Specification;

final class StoreSpecifications {

	private StoreSpecifications() {
	}

	static Specification<StoreJpaEntity> orderedByNameAndId() {
		return (root, query, cb) -> {
			query.orderBy(cb.asc(root.get("name")), cb.asc(root.get("id")));
			return null;
		};
	}

}
