package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface WeekClosureJpaRepository extends JpaRepository<WeekClosureJpaEntity, UUID> {

	Optional<WeekClosureJpaEntity> findByStoreIdAndIsoYearAndWeekNumber(UUID storeId, int isoYear, short weekNumber);

	boolean existsByStoreIdAndIsoYearAndWeekNumber(UUID storeId, int isoYear, short weekNumber);

	List<WeekClosureJpaEntity> findByStoreIdAndIsoYearIn(UUID storeId, Collection<Integer> isoYears);

}
