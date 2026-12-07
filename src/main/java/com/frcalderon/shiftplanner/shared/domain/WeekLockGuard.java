package com.frcalderon.shiftplanner.shared.domain;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public interface WeekLockGuard {

	// Call it before any write to the data of a store week, inside the transaction of the write: it takes the shared
	// lock of the week (so a concurrent closure waits for the write) and rejects closed weeks with WeekClosedException.
	void ensureOpen(UUID storeId, IsoWeek week);

	// No lock: for checks that only need to ignore closed weeks (e.g. conflicts when default hours change)
	Set<IsoWeek> closedWeeks(UUID storeId, Collection<IsoWeek> weeks);

}
