package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ShiftJpaRepository extends JpaRepository<ShiftJpaEntity, UUID> {

	List<ShiftJpaEntity> findByAssignmentIdOrderByDayOfWeekAscStartTimeAscIdAsc(UUID assignmentId);

	List<ShiftJpaEntity> findByAssignmentIdInOrderByAssignmentIdAscDayOfWeekAscStartTimeAscIdAsc(Collection<UUID> assignmentIds);

}
