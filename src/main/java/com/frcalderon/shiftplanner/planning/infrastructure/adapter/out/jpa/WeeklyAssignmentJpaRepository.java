package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface WeeklyAssignmentJpaRepository extends JpaRepository<WeeklyAssignmentJpaEntity, UUID> {

	List<WeeklyAssignmentJpaEntity> findByStoreIdAndIsoYearAndWeekNumberOrderById(UUID storeId, int isoYear,
			short weekNumber);

	boolean existsByStoreIdAndEmployeeIdAndIsoYearAndWeekNumber(UUID storeId, UUID employeeId, int isoYear,
			short weekNumber);

	@Query(value = """
			select id from weekly_assignments
			where employee_id = :employeeId and iso_year = :isoYear and week_number = :weekNumber
			order by id for no key update""", nativeQuery = true)
	List<UUID> lockByEmployeeAndWeek(@Param("employeeId") UUID employeeId, @Param("isoYear") int isoYear,
			@Param("weekNumber") short weekNumber);

}
