package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.out.jpa;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface StoreScheduleJpaRepository extends JpaRepository<StoreScheduleJpaEntity, StoreScheduleId> {

	List<StoreScheduleJpaEntity> findByIdStoreIdAndIdIsoYearAndIdWeekNumberOrderByIdDayOfWeek(UUID storeId,
			int isoYear, short weekNumber);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			insert into store_schedules (store_id, iso_year, week_number, day_of_week, closed, opens_at, closes_at)
			values (:storeId, :isoYear, :weekNumber, :dayOfWeek, :closed, cast(:opensAt as time), cast(:closesAt as time))
			on conflict (store_id, iso_year, week_number, day_of_week) do update
			set closed = excluded.closed, opens_at = excluded.opens_at, closes_at = excluded.closes_at
			""", nativeQuery = true)
	void upsert(@Param("storeId") UUID storeId, @Param("isoYear") int isoYear,
			@Param("weekNumber") short weekNumber, @Param("dayOfWeek") short dayOfWeek,
			@Param("closed") boolean closed, @Param("opensAt") LocalTime opensAt,
			@Param("closesAt") LocalTime closesAt);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "delete from store_schedules where store_id = :storeId and iso_year = :isoYear "
			+ "and week_number = :weekNumber", nativeQuery = true)
	int deleteWeek(@Param("storeId") UUID storeId, @Param("isoYear") int isoYear,
			@Param("weekNumber") short weekNumber);

}
