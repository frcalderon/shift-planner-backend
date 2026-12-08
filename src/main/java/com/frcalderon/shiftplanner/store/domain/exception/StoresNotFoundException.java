package com.frcalderon.shiftplanner.store.domain.exception;

import java.util.Collection;
import java.util.UUID;
import java.util.stream.Collectors;

import com.frcalderon.shiftplanner.shared.domain.exception.ResourceNotFoundException;

public class StoresNotFoundException extends ResourceNotFoundException {

	public StoresNotFoundException(Collection<UUID> ids) {
		super("Stores not found: " + ids.stream().map(UUID::toString).sorted().collect(Collectors.joining(", ")));
	}

}
