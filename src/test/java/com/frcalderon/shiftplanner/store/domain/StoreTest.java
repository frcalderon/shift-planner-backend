package com.frcalderon.shiftplanner.store.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.store.domain.exception.InvalidStoreException;

class StoreTest {

	@Test
	void aNewStoreHasNoIdNorAudit() {
		Store store = new Store(null, "Centro", "Calle 1", null);

		assertThat(store.id()).isNull();
		assertThat(store.audit()).isNull();
	}

	@Test
	void addressIsOptional() {
		assertThat(new Store(null, "Centro", null, null).address()).isNull();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " ", "   ", "\t", "\n" })
	void rejectsMissingOrBlankName(String name) {
		assertThatThrownBy(() -> new Store(null, name, "Calle 1", null))
				.isInstanceOfSatisfying(InvalidStoreException.class, ex -> {
					assertThat(ex.field()).isEqualTo("name");
					assertThat(ex.code()).isEqualTo("Blank");
				});
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " ", "   ", "\t", "\n" })
	void rejectsBlankAddress(String address) {
		assertThatThrownBy(() -> new Store(null, "Centro", address, null))
				.isInstanceOfSatisfying(InvalidStoreException.class, ex -> {
					assertThat(ex.field()).isEqualTo("address");
					assertThat(ex.code()).isEqualTo("Blank");
				});
	}

	@ParameterizedTest
	@ValueSource(strings = { "name", "address" })
	void rejectsNullCharacters(String field) {
		String value = "a\u0000b";
		assertThatThrownBy(() -> new Store(null, field.equals("name") ? value : "Centro",
				field.equals("address") ? value : null, null))
				.isInstanceOfSatisfying(InvalidStoreException.class, ex -> {
					assertThat(ex.field()).isEqualTo(field);
					assertThat(ex.code()).isEqualTo("InvalidCharacter");
				});
	}

}
