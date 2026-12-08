package com.frcalderon.shiftplanner;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.frcalderon.shiftplanner.store.domain.Manager;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerDirectory;

// Stands in for Keycloak in the ITs that are about scoping, not about the Keycloak adapter
public class InMemoryManagerDirectory implements ManagerDirectory {

	private final Map<ManagerId, Manager> managers = new ConcurrentHashMap<>();

	public Manager add(String id, String username) {
		var manager = new Manager(new ManagerId(id), username, "First " + username, "Last " + username,
				username + "@example.com");
		managers.put(manager.id(), manager);
		return manager;
	}

	public void clear() {
		managers.clear();
	}

	@Override
	public List<Manager> findAll() {
		return managers.values().stream().sorted(Comparator.comparing(Manager::username)).toList();
	}

	@Override
	public Optional<Manager> findById(ManagerId id) {
		return Optional.ofNullable(managers.get(id));
	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Config {

		@Bean
		@Primary
		InMemoryManagerDirectory inMemoryManagerDirectory() {
			return new InMemoryManagerDirectory();
		}

	}

}
