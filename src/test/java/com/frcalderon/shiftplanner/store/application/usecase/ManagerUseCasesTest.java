package com.frcalderon.shiftplanner.store.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.store.application.ManagerStoresReplacer;
import com.frcalderon.shiftplanner.store.domain.Manager;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.exception.InvalidManagerException;
import com.frcalderon.shiftplanner.store.domain.exception.ManagerDirectoryUnavailableException;
import com.frcalderon.shiftplanner.store.domain.exception.ManagerNotFoundException;
import com.frcalderon.shiftplanner.store.domain.exception.StoresNotFoundException;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerDirectory;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerStoreRepository;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@ExtendWith(MockitoExtension.class)
class ManagerUseCasesTest {

	@Mock
	private ManagerDirectory directory;

	@Mock
	private ManagerStoreRepository managerStores;

	@Mock
	private StoreRepository stores;

	@Mock
	private ManagerStoresReplacer replacer;

	private final ManagerId id = new ManagerId("sub-1");
	private final UUID storeA = UUID.randomUUID();
	private final UUID storeB = UUID.randomUUID();

	private Manager manager(String id, String username) {
		return new Manager(new ManagerId(id), username, null, null, null);
	}

	private AssignManagerStoresUseCase assign() {
		return new AssignManagerStoresUseCase(directory, replacer);
	}

	@Test
	void listIsOrderedByUsername() {
		given(directory.findAll()).willReturn(List.of(manager("2", "zoe"), manager("1", "ana")));

		assertThat(new ListManagersUseCase(directory).list()).extracting(Manager::username).containsExactly("ana", "zoe");
	}

	@Test
	void listPropagatesTheDirectoryOutage() {
		given(directory.findAll()).willThrow(new ManagerDirectoryUnavailableException(new RuntimeException("down")));

		assertThatThrownBy(() -> new ListManagersUseCase(directory).list())
				.isInstanceOf(ManagerDirectoryUnavailableException.class);
	}

	@Test
	void getReturnsTheAssignedStoresWithoutAskingTheDirectory() {
		given(managerStores.findStoreIds(id)).willReturn(Set.of(storeA));

		assertThat(new GetManagerStoresUseCase(managerStores).get(id)).containsExactly(storeA);
	}

	private ManagerStoresReplacer realReplacer() {
		return new ManagerStoresReplacer(managerStores, stores);
	}

	@Test
	void assignReplacesTheSetAfterCheckingTheManager() {
		var wanted = Set.of(storeA, storeB);
		given(directory.findById(id)).willReturn(Optional.of(manager("sub-1", "ana")));
		given(replacer.replace(id, wanted)).willReturn(wanted);

		assertThat(assign().assign(id, wanted)).isEqualTo(wanted);
	}

	@Test
	void replacerChecksTheStoresAndReplaces() {
		var wanted = Set.of(storeA, storeB);
		given(stores.findExistingIds(wanted)).willReturn(List.of(storeA, storeB));
		given(managerStores.findStoreIds(id)).willReturn(wanted);

		assertThat(realReplacer().replace(id, wanted)).isEqualTo(wanted);
		verify(managerStores).replaceStoreIds(id, wanted);
	}

	@Test
	void unknownOrNonManagerUserIsNotFound() {
		given(directory.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> assign().assign(id, Set.of(storeA))).isInstanceOf(ManagerNotFoundException.class);
		verifyNoInteractions(replacer);
	}

	@Test
	void nullStoreIdsAreRejectedBeforeAnyCall() {
		var withNull = new HashSet<UUID>();
		withNull.add(null);

		assertThatThrownBy(() -> assign().assign(id, withNull)).isInstanceOfSatisfying(InvalidManagerException.class,
				e -> {
					assertThat(e.field()).isEqualTo("storeIds");
					assertThat(e.code()).isEqualTo("NotNull");
				});
		verifyNoInteractions(directory, replacer);
	}

	@Test
	void missingStoresAreReportedAndNothingChanges() {
		given(stores.findExistingIds(Set.of(storeA, storeB))).willReturn(List.of(storeA));

		assertThatThrownBy(() -> realReplacer().replace(id, Set.of(storeA, storeB)))
				.isInstanceOf(StoresNotFoundException.class).hasMessageContaining(storeB.toString())
				.hasMessageNotContaining(storeA.toString());
		verify(managerStores, never()).replaceStoreIds(id, Set.of(storeA, storeB));
	}

	@Test
	void managerIdsMustBeValid() {
		assertThatThrownBy(() -> new ManagerId(" ")).isInstanceOf(InvalidManagerException.class);
		assertThatThrownBy(() -> new ManagerId("a".repeat(256))).isInstanceOf(InvalidManagerException.class);
		assertThatThrownBy(() -> new ManagerId("a\0b")).isInstanceOf(InvalidManagerException.class);
	}

}
