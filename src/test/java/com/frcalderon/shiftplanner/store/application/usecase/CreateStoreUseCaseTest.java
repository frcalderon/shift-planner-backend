package com.frcalderon.shiftplanner.store.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.InvalidStoreException;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@ExtendWith(MockitoExtension.class)
class CreateStoreUseCaseTest {

	@Mock
	private StoreRepository stores;

	@Test
	void persistsANewStoreWithoutIdOrAuditAndReturnsTheResult() {
		given(stores.save(any())).willAnswer(invocation -> invocation.getArgument(0));
		ArgumentCaptor<Store> captor = ArgumentCaptor.forClass(Store.class);

		Store created = new CreateStoreUseCase(stores).create("Centro", "Calle 1");

		verify(stores).save(captor.capture());
		assertThat(captor.getValue().id()).isNull();
		assertThat(captor.getValue().audit()).isNull();
		assertThat(captor.getValue().name()).isEqualTo("Centro");
		assertThat(created).isSameAs(captor.getValue());
	}

	@Test
	void rejectsInvalidNameWithoutTouchingTheRepository() {
		assertThatThrownBy(() -> new CreateStoreUseCase(stores).create(" ", null))
				.isInstanceOf(InvalidStoreException.class);
		verifyNoInteractions(stores);
	}

}
