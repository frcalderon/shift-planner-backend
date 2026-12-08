package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface WeekPublicationJpaRepository extends JpaRepository<WeekPublicationJpaEntity, UUID> {

	Optional<WeekPublicationJpaEntity> findByStoreIdAndIsoYearAndWeekNumber(UUID storeId, int isoYear,
			short weekNumber);

}
