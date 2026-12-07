package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import jakarta.persistence.criteria.Predicate;

final class BalanceMovementSpecifications {

	private BalanceMovementSpecifications() {
	}

	static Specification<BalanceMovementJpaEntity> of(UUID employeeId, BalanceMovementType type,
			Instant fromInclusive, Instant toExclusive) {
		return (root, query, cb) -> {
			if (!Long.class.equals(query.getResultType())) {
				query.orderBy(cb.desc(root.get("createdAt")), cb.desc(root.get("id")));
			}
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(cb.equal(root.get("employeeId"), employeeId));
			if (type != null) {
				predicates.add(cb.equal(root.get("type"), type));
			}
			if (fromInclusive != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), fromInclusive));
			}
			if (toExclusive != null) {
				predicates.add(cb.lessThan(root.<Instant>get("createdAt"), toExclusive));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

}
