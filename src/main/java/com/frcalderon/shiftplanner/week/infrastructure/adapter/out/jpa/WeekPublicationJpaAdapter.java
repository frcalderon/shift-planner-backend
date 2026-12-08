package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.WeekPublication;
import com.frcalderon.shiftplanner.week.domain.repository.WeekPublicationRepository;

@Component
class WeekPublicationJpaAdapter implements WeekPublicationRepository {

	private final WeekPublicationJpaRepository repository;
	private final WeekPublicationJpaMapper mapper;

	WeekPublicationJpaAdapter(WeekPublicationJpaRepository repository, WeekPublicationJpaMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Override
	public Optional<WeekPublication> find(UUID storeId, IsoWeek week) {
		return repository.findByStoreIdAndIsoYearAndWeekNumber(storeId, week.year(), (short) week.week())
				.map(mapper::toDomain);
	}

	@Override
	public WeekPublication save(WeekPublication publication) {
		var entity = publication.id() == null ? new WeekPublicationJpaEntity()
				: repository.findById(publication.id()).orElseGet(WeekPublicationJpaEntity::new);
		mapper.update(entity, publication);
		return mapper.toDomain(repository.saveAndFlush(entity));
	}

}
