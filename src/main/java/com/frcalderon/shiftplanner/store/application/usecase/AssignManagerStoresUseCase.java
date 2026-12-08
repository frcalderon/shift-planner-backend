package com.frcalderon.shiftplanner.store.application.usecase;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.frcalderon.shiftplanner.store.application.ManagerStoresReplacer;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.exception.InvalidManagerException;
import com.frcalderon.shiftplanner.store.domain.exception.ManagerNotFoundException;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerDirectory;

@Service
public class AssignManagerStoresUseCase {

	private final ManagerDirectory directory;
	private final ManagerStoresReplacer replacer;

	public AssignManagerStoresUseCase(ManagerDirectory directory, ManagerStoresReplacer replacer) {
		this.directory = directory;
		this.replacer = replacer;
	}

	public Set<UUID> assign(ManagerId managerId, Set<UUID> storeIds) {
		if (storeIds.stream().anyMatch(Objects::isNull)) {
			throw new InvalidManagerException("storeIds", "NotNull", "Store ids must not be null");
		}
		directory.findById(managerId).orElseThrow(() -> new ManagerNotFoundException(managerId));
		return replacer.replace(managerId, storeIds);
	}

}
