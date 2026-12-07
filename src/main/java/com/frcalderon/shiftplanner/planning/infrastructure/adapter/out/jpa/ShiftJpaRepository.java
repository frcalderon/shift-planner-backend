package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.time.LocalTime;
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
			select s.id as id, a.isoYear as isoYear, a.weekNumber as weekNumber, s.dayOfWeek as dayOfWeek,
			s.startTime as startTime, s.endTime as endTime
			from ShiftJpaEntity s, WeeklyAssignmentJpaEntity a
			where s.assignmentId = a.id and a.storeId = :storeId and (a.isoYear > :isoYear
			or (a.isoYear = :isoYear and a.weekNumber >= :weekNumber))
			order by a.isoYear, a.weekNumber, s.dayOfWeek, s.startTime, s.id""")
	List<ScheduledShiftRow> findByStoreFromWeek(@Param("storeId") UUID storeId, @Param("isoYear") int isoYear,
			@Param("weekNumber") short weekNumber);

	@Query("""
			select s.id as id, a.isoYear as isoYear, a.weekNumber as weekNumber, s.dayOfWeek as dayOfWeek,
			s.startTime as startTime, s.endTime as endTime
			from ShiftJpaEntity s, WeeklyAssignmentJpaEntity a
			where s.assignmentId = a.id and a.storeId = :storeId and a.isoYear = :isoYear
			and a.weekNumber = :weekNumber
			order by s.dayOfWeek, s.startTime, s.id""")
	List<ScheduledShiftRow> findByStoreAndWeek(@Param("storeId") UUID storeId, @Param("isoYear") int isoYear,
			@Param("weekNumber") short weekNumber);

	interface ScheduledShiftRow {

		UUID getId();

		int getIsoYear();

		short getWeekNumber();

		short getDayOfWeek();

		LocalTime getStartTime();

		LocalTime getEndTime();

	}

	@Query("""
			select s from ShiftJpaEntity s, WeeklyAssignmentJpaEntity a
			where s.assignmentId = a.id and a.employeeId = :employeeId and a.isoYear = :isoYear
			and a.weekNumber = :weekNumber
			order by s.dayOfWeek, s.startTime, s.id""")
	List<ShiftJpaEntity> findByEmployeeAndWeek(@Param("employeeId") UUID employeeId, @Param("isoYear") int isoYear,
			@Param("weekNumber") short weekNumber);

}
