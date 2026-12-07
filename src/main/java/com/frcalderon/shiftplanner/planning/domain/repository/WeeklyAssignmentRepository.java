package com.frcalderon.shiftplanner.planning.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

public interface WeeklyAssignmentRepository {

	WeeklyAssignment save(WeeklyAssignment assignment);

	Optional<WeeklyAssignment> findById(UUID id);

	List<WeeklyAssignment> findByStoreAndWeek(UUID storeId, IsoWeek week);

	boolean existsByStoreAndEmployeeAndWeek(UUID storeId, UUID employeeId, IsoWeek week);

	void lockByEmployeeAndWeek(UUID employeeId, IsoWeek week);

	void delete(WeeklyAssignment assignment);

}
