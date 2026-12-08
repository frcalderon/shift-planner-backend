package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.out.jpa.ConstraintViolations;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreHasAssignmentsException;
import com.frcalderon.shiftplanner.store.domain.exception.StoreHasBalanceMovementsException;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@Component
class StoreJpaAdapter implements StoreRepository {

	private static final String BALANCE_MOVEMENTS_FK = "fk_balance_movements_store";
	private static final String ASSIGNMENTS_FK_CONSTRAINT = "fk_weekly_assignments_store";

	private final StoreJpaRepository repository;
	private final StoreJpaMapper mapper;

	StoreJpaAdapter(StoreJpaRepository repository, StoreJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public Store save(Store store) {
		return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(store)));
	}

	@Override
	public Optional<Store> findById(UUID id) {
		return repository.findById(id).map(mapper::toDomain);
	}

	@Override
	public PageResult<Store> findAll(int page, int size) {
		Page<StoreJpaEntity> result = repository.findAll(StoreSpecifications.orderedByNameAndId(),
				PageRequest.of(page, size));
		return new PageResult<>(result.map(mapper::toDomain).getContent(), result.getNumber(),
				result.getSize(), result.getTotalElements());
	}

	@Override
	public PageResult<Store> findAllByIds(Collection<UUID> ids, int page, int size) {
		if (ids.isEmpty()) {
			return new PageResult<>(List.of(), page, size, 0);
		}
		Page<StoreJpaEntity> result = repository.findAll(
				StoreSpecifications.idIn(ids).and(StoreSpecifications.orderedByNameAndId()), PageRequest.of(page, size));
		return new PageResult<>(result.map(mapper::toDomain).getContent(), result.getNumber(),
				result.getSize(), result.getTotalElements());
	}

	@Override
	public List<UUID> findExistingIds(Collection<UUID> ids) {
		return repository.findAllById(ids).stream().map(StoreJpaEntity::getId).toList();
	}

	@Override
	public void delete(Store store) {
		try {
			repository.delete(mapper.toEntity(store));
			repository.flush();
		}
		catch (DataIntegrityViolationException ex) {
			if (ConstraintViolations.isViolationOf(ex, BALANCE_MOVEMENTS_FK)) {
				throw new StoreHasBalanceMovementsException(store.id());
			}
			if (ConstraintViolations.isViolationOf(ex, ASSIGNMENTS_FK_CONSTRAINT)) {
				throw new StoreHasAssignmentsException(store.id());
			}
			throw ex;
		}
	}

}
