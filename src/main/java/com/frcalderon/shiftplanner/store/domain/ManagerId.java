package com.frcalderon.shiftplanner.store.domain;

import com.frcalderon.shiftplanner.store.domain.exception.InvalidManagerException;

public record ManagerId(String value) {

	public ManagerId {
		if (value == null || value.isBlank()) {
			throw new InvalidManagerException("managerId", "Blank", "The manager id must not be blank");
		}
		if (value.length() > 255 || value.indexOf('\0') >= 0) {
			throw new InvalidManagerException("managerId", "InvalidCharacter", "The manager id is not valid");
		}
	}

}
