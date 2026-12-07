package com.frcalderon.shiftplanner.planning.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public interface ShiftRepository {

	Shift save(Shift shift);

	Optional<Shift> findById(UUID id);

	List<Shift> findByAssignmentId(UUID assignmentId);

	List<Shift> findByAssignmentIds(Collection<UUID> assignmentIds);

	List<Shift> findByEmployeeAndWeek(UUID employeeId, IsoWeek week);

	void delete(Shift shift);

}
