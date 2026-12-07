package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Component
class WeekLocks {

	@PersistenceContext
	private EntityManager entityManager;

	// The only place that defines the lock key of a store week: collisions of the hash only cause waits
	static String key(UUID storeId, IsoWeek week) {
		return "week:" + storeId + ":" + week.year() + ":" + week.week();
	}

	void lockExclusive(UUID storeId, IsoWeek week) {
		lock("pg_advisory_xact_lock", storeId, week);
	}

	void lockShared(UUID storeId, IsoWeek week) {
		lock("pg_advisory_xact_lock_shared", storeId, week);
	}

	private void lock(String function, UUID storeId, IsoWeek week) {
		entityManager.createNativeQuery("select count(*) from (select " + function
				+ "(hashtextextended(:key, 0))) as locked").setParameter("key", key(storeId, week)).getSingleResult();
	}

}
