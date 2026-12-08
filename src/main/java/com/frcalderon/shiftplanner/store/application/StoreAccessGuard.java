package com.frcalderon.shiftplanner.store.application;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.shared.domain.security.CurrentUser;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUserProvider;
import com.frcalderon.shiftplanner.shared.domain.security.Role;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.exception.StoreAccessDeniedException;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerStoreRepository;

/**
 * Every use case that reads or writes data belonging to a store must call it before touching that data.
 * ADMIN is never restricted. No current user means internal work (async listeners) and is unrestricted: that is safe
 * because ArchitectureTest forces a role annotation on every controller, so no HTTP request reaches a use case
 * without an authenticated ADMIN or MANAGER.
 */
@Service
@Transactional(readOnly = true)
public class StoreAccessGuard {

	private final CurrentUserProvider currentUser;
	private final ManagerStoreRepository managerStores;

	public StoreAccessGuard(CurrentUserProvider currentUser, ManagerStoreRepository managerStores) {
		this.currentUser = currentUser;
		this.managerStores = managerStores;
	}

	public void ensureCanAccess(UUID storeId) {
		restrictedStoreIds().ifPresent(allowed -> {
			if (!allowed.contains(storeId)) {
				throw new StoreAccessDeniedException();
			}
		});
	}

	public boolean canAccess(UUID storeId) {
		return restrictedStoreIds().map(allowed -> allowed.contains(storeId)).orElse(true);
	}

	/** Empty when the current user can see every store, otherwise the stores they may access. */
	public Optional<Set<UUID>> restrictedStoreIds() {
		Optional<CurrentUser> user = currentUser.current();
		if (user.isEmpty() || user.get().hasRole(Role.ADMIN)) {
			return Optional.empty();
		}
		if (user.get().hasRole(Role.MANAGER)) {
			return Optional.of(managerStores.findStoreIds(new ManagerId(user.get().id())));
		}
		return Optional.of(Set.of());
	}

}
