package com.frcalderon.shiftplanner.store.infrastructure.adapter.in.rest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.ManagersApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ManagerResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ManagerStoresRequest;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.ManagerStoresResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOnly;
import com.frcalderon.shiftplanner.store.application.usecase.AssignManagerStoresUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.GetManagerStoresUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.ListManagersUseCase;
import com.frcalderon.shiftplanner.store.domain.ManagerId;

@RestController
@AdminOnly
class ManagerController implements ManagersApi {

	private final ListManagersUseCase listManagers;
	private final GetManagerStoresUseCase getManagerStores;
	private final AssignManagerStoresUseCase assignManagerStores;

	ManagerController(ListManagersUseCase listManagers, GetManagerStoresUseCase getManagerStores,
			AssignManagerStoresUseCase assignManagerStores) {
		this.listManagers = listManagers;
		this.getManagerStores = getManagerStores;
		this.assignManagerStores = assignManagerStores;
	}

	@Override
	public ResponseEntity<List<ManagerResponse>> listManagers() {
		return ResponseEntity.ok(listManagers.list().stream()
				.map(manager -> new ManagerResponse().id(manager.id().value()).username(manager.username())
						.firstName(manager.firstName()).lastName(manager.lastName()).email(manager.email()))
				.toList());
	}

	@Override
	public ResponseEntity<ManagerStoresResponse> getManagerStores(String managerId) {
		var id = new ManagerId(managerId);
		return ResponseEntity.ok(response(id, getManagerStores.get(id)));
	}

	@Override
	public ResponseEntity<ManagerStoresResponse> replaceManagerStores(String managerId,
			ManagerStoresRequest request) {
		var id = new ManagerId(managerId);
		return ResponseEntity.ok(response(id, assignManagerStores.assign(id, new HashSet<>(request.getStoreIds()))));
	}

	private static ManagerStoresResponse response(ManagerId id, Set<UUID> storeIds) {
		return new ManagerStoresResponse().managerId(id.value())
				.storeIds(storeIds.stream().sorted().toList());
	}

}
