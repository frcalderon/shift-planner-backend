package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ShiftJpaRepository extends JpaRepository<ShiftJpaEntity, UUID> {

	List<ShiftJpaEntity> findByAssignmentIdOrderByDayOfWeekAscStartTimeAscIdAsc(UUID assignmentId);

	List<ShiftJpaEntity> findByAssignmentIdInOrderByAssignmentIdAscDayOfWeekAscStartTimeAscIdAsc(Collection<UUID> assignmentIds);

	@Query("""
			select s from ShiftJpaEntity s, WeeklyAssignmentJpaEntity a
			where s.assignmentId = a.id and a.employeeId = :employeeId and a.isoYear = :isoYear
			and a.weekNumber = :weekNumber
			order by s.dayOfWeek, s.startTime, s.id""")
	List<ShiftJpaEntity> findByEmployeeAndWeek(@Param("employeeId") UUID employeeId, @Param("isoYear") int isoYear,
			@Param("weekNumber") short weekNumber);

}
