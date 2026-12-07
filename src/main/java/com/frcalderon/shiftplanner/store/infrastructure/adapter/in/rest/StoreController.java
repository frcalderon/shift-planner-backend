package com.frcalderon.shiftplanner.store.infrastructure.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api.StoresApi;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.StorePage;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.StoreRequest;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.model.StoreResponse;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOnly;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;
import com.frcalderon.shiftplanner.store.application.usecase.CreateStoreUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.DeleteStoreUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.ListStoresUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.UpdateStoreUseCase;

@RestController
@AdminOrManager
class StoreController implements StoresApi {

	private final CreateStoreUseCase createStoreUseCase;
	private final GetStoreUseCase getStoreUseCase;
	private final ListStoresUseCase listStoresUseCase;
	private final UpdateStoreUseCase updateStoreUseCase;
	private final DeleteStoreUseCase deleteStoreUseCase;
	private final StoreRestMapper mapper;

	StoreController(CreateStoreUseCase createStoreUseCase, GetStoreUseCase getStoreUseCase,
			ListStoresUseCase listStoresUseCase, UpdateStoreUseCase updateStoreUseCase,
			DeleteStoreUseCase deleteStoreUseCase, StoreRestMapper mapper) {
		this.createStoreUseCase = createStoreUseCase;
		this.getStoreUseCase = getStoreUseCase;
		this.listStoresUseCase = listStoresUseCase;
		this.updateStoreUseCase = updateStoreUseCase;
		this.deleteStoreUseCase = deleteStoreUseCase;
		this.mapper = mapper;
	}

	@Override
	public ResponseEntity<StorePage> listStores(Integer page, Integer size) {
		return ResponseEntity.ok(mapper.toPage(listStoresUseCase.list(page, size)));
	}

	@Override
	@AdminOnly
	public ResponseEntity<StoreResponse> createStore(StoreRequest storeRequest) {
		var store = createStoreUseCase.create(storeRequest.getName(), storeRequest.getAddress());
		return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(store));
	}

	@Override
	public ResponseEntity<StoreResponse> getStore(UUID id) {
		return ResponseEntity.ok(mapper.toResponse(getStoreUseCase.get(id)));
	}

	@Override
	@AdminOnly
	public ResponseEntity<StoreResponse> updateStore(UUID id, Long ifMatch, StoreRequest storeRequest) {
		var store = updateStoreUseCase.update(id, ifMatch, storeRequest.getName(), storeRequest.getAddress());
		return ResponseEntity.ok(mapper.toResponse(store));
	}

	@Override
	@AdminOnly
	public ResponseEntity<Void> deleteStore(UUID id, Long ifMatch) {
		deleteStoreUseCase.delete(id, ifMatch);
		return ResponseEntity.noContent().build();
	}

}
