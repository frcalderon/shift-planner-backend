package com.frcalderon.shiftplanner.employee.infrastructure.adapter.out.jpa;

import org.springframework.data.jpa.domain.Specification;

final class EmployeeSpecifications {

	private EmployeeSpecifications() {
	}

	static Specification<EmployeeJpaEntity> orderedByNameAndId() {
		return (root, query, cb) -> {
			query.orderBy(cb.asc(root.get("name")), cb.asc(root.get("id")));
			return null;
		};
	}

}
