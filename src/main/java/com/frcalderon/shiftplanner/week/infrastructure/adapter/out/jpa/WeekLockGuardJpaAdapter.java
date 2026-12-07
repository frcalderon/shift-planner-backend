package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;

@Component
class WeekLockGuardJpaAdapter implements WeekLockGuard {

	private final WeekLocks locks;
	private final WeekClosureJpaRepository repository;

	WeekLockGuardJpaAdapter(WeekLocks locks, WeekClosureJpaRepository repository) {
		this.locks = locks;
		this.repository = repository;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void ensureOpen(UUID storeId, IsoWeek week) {
		locks.lockShared(storeId, week);
		if (repository.existsByStoreIdAndIsoYearAndWeekNumber(storeId, week.year(), (short) week.week())) {
			throw new WeekClosedException(storeId, week);
		}
	}

	@Override
	@Transactional(readOnly = true)
	public Set<IsoWeek> closedWeeks(UUID storeId, Collection<IsoWeek> weeks) {
		if (weeks.isEmpty()) {
			return Set.of();
		}
		var years = weeks.stream().map(IsoWeek::year).collect(Collectors.toSet());
		return repository.findByStoreIdAndIsoYearIn(storeId, years).stream()
				.map(closure -> new IsoWeek(closure.getIsoYear(), closure.getWeekNumber()))
				.filter(weeks::contains).collect(Collectors.toSet());
	}

}
