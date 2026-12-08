package com.frcalderon.shiftplanner.store.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.shared.domain.security.CurrentUser;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUserProvider;
import com.frcalderon.shiftplanner.shared.domain.security.Role;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.exception.StoreAccessDeniedException;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerStoreRepository;

@ExtendWith(MockitoExtension.class)
class StoreAccessGuardTest {

	@Mock
	private CurrentUserProvider currentUser;

	@Mock
	private ManagerStoreRepository managerStores;

	private final UUID assigned = UUID.randomUUID();
	private final UUID other = UUID.randomUUID();

	private StoreAccessGuard guard() {
		return new StoreAccessGuard(currentUser, managerStores);
	}

	private void user(Role... roles) {
		given(currentUser.current()).willReturn(Optional.of(new CurrentUser("sub-1", "user", Set.of(roles))));
	}

	@Test
	void withoutAUserNothingIsRestricted() {
		given(currentUser.current()).willReturn(Optional.empty());

		assertThat(guard().restrictedStoreIds()).isEmpty();
		assertThatCode(() -> guard().ensureCanAccess(other)).doesNotThrowAnyException();
		verifyNoInteractions(managerStores);
	}

	@Test
	void adminIsNeverRestricted() {
		user(Role.ADMIN);

		assertThat(guard().restrictedStoreIds()).isEmpty();
		assertThatCode(() -> guard().ensureCanAccess(other)).doesNotThrowAnyException();
		verifyNoInteractions(managerStores);
	}

	@Test
	void adminWinsOverManager() {
		user(Role.ADMIN, Role.MANAGER);

		assertThat(guard().restrictedStoreIds()).isEmpty();
		verifyNoInteractions(managerStores);
	}

	@Test
	void managerCanAccessTheirStores() {
		user(Role.MANAGER);
		given(managerStores.findStoreIds(new ManagerId("sub-1"))).willReturn(Set.of(assigned));

		assertThatCode(() -> guard().ensureCanAccess(assigned)).doesNotThrowAnyException();
	}

	@Test
	void managerCannotAccessAnotherStore() {
		user(Role.MANAGER);
		given(managerStores.findStoreIds(new ManagerId("sub-1"))).willReturn(Set.of(assigned));

		assertThatThrownBy(() -> guard().ensureCanAccess(other)).isInstanceOf(StoreAccessDeniedException.class);
		assertThat(guard().restrictedStoreIds()).contains(Set.of(assigned));
	}

	@Test
	void managerWithoutStoresCanAccessNothing() {
		user(Role.MANAGER);
		given(managerStores.findStoreIds(new ManagerId("sub-1"))).willReturn(Set.of());

		assertThatThrownBy(() -> guard().ensureCanAccess(assigned)).isInstanceOf(StoreAccessDeniedException.class);
		assertThat(guard().restrictedStoreIds()).contains(Set.of());
	}

	@Test
	void aUserWithoutKnownRolesCanAccessNothing() {
		user();

		assertThatThrownBy(() -> guard().ensureCanAccess(assigned)).isInstanceOf(StoreAccessDeniedException.class);
		verifyNoInteractions(managerStores);
	}

	@Test
	void canAccessDoesNotThrow() {
		user(Role.MANAGER);
		given(managerStores.findStoreIds(new ManagerId("sub-1"))).willReturn(Set.of(assigned));

		assertThat(guard().canAccess(assigned)).isTrue();
		assertThat(guard().canAccess(other)).isFalse();
	}

	@Test
	void canAccessIsTrueForAdminAndInternalCalls() {
		given(currentUser.current()).willReturn(Optional.empty());

		assertThat(guard().canAccess(other)).isTrue();
	}

}
