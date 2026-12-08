package com.frcalderon.shiftplanner.store.application.usecase;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.frcalderon.shiftplanner.store.domain.Manager;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerDirectory;

@Service
public class ListManagersUseCase {

	private final ManagerDirectory directory;

	public ListManagersUseCase(ManagerDirectory directory) {
		this.directory = directory;
	}

	public List<Manager> list() {
		return directory.findAll().stream().sorted(Comparator.comparing(Manager::username)).toList();
	}

}
