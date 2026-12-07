package com.frcalderon.shiftplanner.store.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.store.application.mapper.StoreMapperImpl;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@ExtendWith(MockitoExtension.class)
class DeleteStoreUseCaseTest {

	@Mock
	private StoreRepository stores;

	private final Instant now = Instant.parse("2026-10-19T10:00:00Z");
	private final Store existing = new Store(UUID.randomUUID(), "Centro", "Calle 1",
			new Audit(now, "system", now, "system", 2L));

	@Test
	void deletesTheStoreWithTheVersionSentByTheClient() {
		given(stores.findById(existing.id())).willReturn(Optional.of(existing));

		new DeleteStoreUseCase(stores, new StoreMapperImpl()).delete(existing.id(), 5);

		verify(stores).delete(new Store(existing.id(), "Centro", "Calle 1", new Audit(now, "system", now, "system", 5L)));
	}

	@Test
	void missingStoreIsReported() {
		UUID id = UUID.randomUUID();
		given(stores.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> new DeleteStoreUseCase(stores, new StoreMapperImpl()).delete(id, 0))
				.isInstanceOf(StoreNotFoundException.class);
		verify(stores, never()).delete(any());
	}

}
