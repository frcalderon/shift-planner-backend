package com.frcalderon.shiftplanner.store.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.store.application.mapper.StoreMapperImpl;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.InvalidStoreException;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@ExtendWith(MockitoExtension.class)
class UpdateStoreUseCaseTest {

	@Mock
	private StoreRepository stores;

	private UpdateStoreUseCase updateStore;
	private final Instant now = Instant.parse("2026-10-19T10:00:00Z");
	private final Store existing = new Store(UUID.randomUUID(), "Centro", "Calle 1",
			new Audit(now, "system", now, "system", 3L));

	@BeforeEach
	void setUp() {
		updateStore = new UpdateStoreUseCase(stores, new StoreMapperImpl());
	}

	@Test
	void savesTheNewFieldsWithTheVersionSentByTheClient() {
		given(stores.findById(existing.id())).willReturn(Optional.of(existing));
		given(stores.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		Store updated = updateStore.update(existing.id(), 2, "Norte", null);

		Store expected = new Store(existing.id(), "Norte", null, new Audit(now, "system", now, "system", 2L));
		assertThat(updated).isEqualTo(expected);
		verify(stores).save(expected);
	}

	@Test
	void missingStoreIsReported() {
		UUID id = UUID.randomUUID();
		given(stores.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> updateStore.update(id, 0, "Norte", null))
				.isInstanceOf(StoreNotFoundException.class);
		verify(stores, never()).save(any());
	}

	@Test
	void invalidContentIsRejectedBeforeSaving() {
		given(stores.findById(existing.id())).willReturn(Optional.of(existing));

		assertThatThrownBy(() -> updateStore.update(existing.id(), 99, " ", null))
				.isInstanceOf(InvalidStoreException.class);
		verify(stores, never()).save(any());
	}

}
