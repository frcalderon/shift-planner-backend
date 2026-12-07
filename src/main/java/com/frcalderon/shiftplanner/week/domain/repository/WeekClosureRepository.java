package com.frcalderon.shiftplanner.week.domain.repository;

import java.util.Optional;
import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;

public interface WeekClosureRepository {

	// transaction-scoped: held until commit or rollback, waits for any other holder
	void lockExclusive(UUID storeId, IsoWeek week);

	Optional<WeekClosure> find(UUID storeId, IsoWeek week);

	// throws WeekAlreadyClosedException when the week already has a closure
	WeekClosure save(WeekClosure closure);

}
