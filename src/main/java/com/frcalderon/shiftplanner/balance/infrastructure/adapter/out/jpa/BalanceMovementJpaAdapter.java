package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.repository.BalanceMovementRepository;

@Component
class BalanceMovementJpaAdapter implements BalanceMovementRepository {

	private final BalanceMovementJpaRepository repository;
	private final BalanceMovementJpaMapper mapper;

	BalanceMovementJpaAdapter(BalanceMovementJpaRepository repository, BalanceMovementJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public BalanceMovement save(BalanceMovement movement) {
		if (movement.id() != null) {
			throw new IllegalArgumentException("balance movements are immutable: id must be null");
		}
		return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(movement)));
	}

}
