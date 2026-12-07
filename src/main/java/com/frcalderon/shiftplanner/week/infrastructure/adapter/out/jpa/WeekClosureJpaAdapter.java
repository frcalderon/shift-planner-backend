package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.out.jpa.ConstraintViolations;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;
import com.frcalderon.shiftplanner.week.domain.exception.WeekAlreadyClosedException;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;

@Component
class WeekClosureJpaAdapter implements WeekClosureRepository {

	private static final String UNIQUE_CONSTRAINT = "uq_week_closures_store_week";

	private final WeekClosureJpaRepository repository;
	private final WeekClosureJpaMapper mapper;
	private final WeekLocks locks;

	WeekClosureJpaAdapter(WeekClosureJpaRepository repository, WeekClosureJpaMapper mapper, WeekLocks locks) {
		this.repository = repository;
		this.mapper = mapper;
		this.locks = locks;
	}

	@Override
	public void lockExclusive(UUID storeId, IsoWeek week) {
		locks.lockExclusive(storeId, week);
	}

	@Override
	public Optional<WeekClosure> find(UUID storeId, IsoWeek week) {
		return repository.findByStoreIdAndIsoYearAndWeekNumber(storeId, week.year(), (short) week.week())
				.map(mapper::toDomain);
	}

	@Override
	public WeekClosure save(WeekClosure closure) {
		try {
			return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(closure)));
		}
		catch (DataIntegrityViolationException ex) {
			if (ConstraintViolations.isViolationOf(ex, UNIQUE_CONSTRAINT)) {
				throw new WeekAlreadyClosedException(closure.storeId(), closure.week());
			}
			throw ex;
		}
	}

}
