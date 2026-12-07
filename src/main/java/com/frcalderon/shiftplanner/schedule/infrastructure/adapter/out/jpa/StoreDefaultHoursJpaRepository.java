package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.out.jpa;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface StoreDefaultHoursJpaRepository extends JpaRepository<StoreDefaultHoursJpaEntity, StoreDefaultHoursId> {

	List<StoreDefaultHoursJpaEntity> findByIdStoreIdOrderByIdDayOfWeek(UUID storeId);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			insert into store_default_hours (store_id, day_of_week, closed, opens_at, closes_at)
			values (:storeId, :dayOfWeek, :closed, cast(:opensAt as time), cast(:closesAt as time))
			on conflict (store_id, day_of_week) do update
			set closed = excluded.closed, opens_at = excluded.opens_at, closes_at = excluded.closes_at
			""", nativeQuery = true)
	void upsert(@Param("storeId") UUID storeId, @Param("dayOfWeek") short dayOfWeek,
			@Param("closed") boolean closed, @Param("opensAt") LocalTime opensAt,
			@Param("closesAt") LocalTime closesAt);

}
