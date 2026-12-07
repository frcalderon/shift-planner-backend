package com.frcalderon.shiftplanner.planning.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.planning.domain.Shift;

public interface ShiftRepository {

	Shift save(Shift shift);

	Optional<Shift> findById(UUID id);

	List<Shift> findByAssignmentId(UUID assignmentId);

	List<Shift> findByAssignmentIds(Collection<UUID> assignmentIds);

	void delete(Shift shift);

}
