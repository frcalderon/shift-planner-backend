package com.frcalderon.shiftplanner.store.domain;

import java.util.UUID;

import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.store.domain.exception.InvalidStoreException;

public record Store(UUID id, String name, String address, Audit audit) {

	public Store {
		if (name == null || name.isBlank()) {
			throw new InvalidStoreException("name", "Blank", "name must not be blank");
		}
		// PostgreSQL rejects NUL in text columns: without this check it would end in a 500
		if (name.indexOf('\0') >= 0) {
			throw new InvalidStoreException("name", "InvalidCharacter", "name must not contain null characters");
		}
		if (address != null && address.isBlank()) {
			throw new InvalidStoreException("address", "Blank", "address must not be blank");
		}
		if (address != null && address.indexOf('\0') >= 0) {
			throw new InvalidStoreException("address", "InvalidCharacter", "address must not contain null characters");
		}
	}

}
