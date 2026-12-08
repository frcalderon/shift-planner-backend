package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerStoreRepository;

@Component
class ManagerStoreJpaAdapter implements ManagerStoreRepository {

	private final ManagerStoreJpaRepository repository;
	private final AuditorAware<String> auditor;

	ManagerStoreJpaAdapter(ManagerStoreJpaRepository repository, AuditorAware<String> auditor) {
		this.repository = repository;
		this.auditor = auditor;
	}

	@Override
	public Set<UUID> findStoreIds(ManagerId managerId) {
		return repository.findByManagerId(managerId.value()).stream().map(ManagerStoreJpaEntity::getStoreId)
				.collect(Collectors.toUnmodifiableSet());
	}

	@Override
	public void replaceStoreIds(ManagerId managerId, Set<UUID> storeIds) {
		if (storeIds.isEmpty()) {
			repository.deleteAllByManagerId(managerId.value());
			return;
		}
		repository.deleteByManagerIdAndStoreIdNotIn(managerId.value(), storeIds);
		var by = auditor.getCurrentAuditor().orElse("system");
		storeIds.forEach(id -> repository.insertIfAbsent(managerId.value(), id, by));
	}

}
