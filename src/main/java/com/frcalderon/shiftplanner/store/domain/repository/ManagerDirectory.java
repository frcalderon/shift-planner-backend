package com.frcalderon.shiftplanner.store.domain.repository;

import java.util.List;
import java.util.Optional;

import com.frcalderon.shiftplanner.store.domain.Manager;
import com.frcalderon.shiftplanner.store.domain.ManagerId;

public interface ManagerDirectory {

	List<Manager> findAll();

	Optional<Manager> findById(ManagerId id);

}
