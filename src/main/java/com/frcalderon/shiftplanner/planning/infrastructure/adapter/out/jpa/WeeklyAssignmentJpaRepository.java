package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface WeeklyAssignmentJpaRepository extends JpaRepository<WeeklyAssignmentJpaEntity, UUID> {

	List<WeeklyAssignmentJpaEntity> findByStoreIdAndIsoYearAndWeekNumberOrderById(UUID storeId, int isoYear,
			short weekNumber);

	boolean existsByStoreIdAndEmployeeIdAndIsoYearAndWeekNumber(UUID storeId, UUID employeeId, int isoYear,
			short weekNumber);

}
