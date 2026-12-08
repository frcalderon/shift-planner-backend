package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.repository.ManagerStoreRepository;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@IntegrationTest
@Transactional
class ManagerStoreJpaAdapterIT {

	@Autowired
	private ManagerStoreRepository managerStores;

	@Autowired
	private StoreRepository stores;

	@Autowired
	private JdbcTemplate jdbc;

	private final ManagerId manager = new ManagerId("m1");

	@BeforeEach
	void clean() {
		jdbc.execute("truncate table stores cascade");
	}

	@Test
	void replaceKeepsExistingAddsNewAndRemovesTheRest() {
		var a = stores.save(new Store(null, "A", null, null)).id();
		var b = stores.save(new Store(null, "B", null, null)).id();
		var c = stores.save(new Store(null, "C", null, null)).id();

		managerStores.replaceStoreIds(manager, Set.of(a, b));
		managerStores.replaceStoreIds(manager, Set.of(b, c));

		assertThat(managerStores.findStoreIds(manager)).containsExactlyInAnyOrder(b, c);
		assertThat(managerStores.findStoreIds(new ManagerId("other"))).isEmpty();
	}

	@Test
	void replaceWithEmptyClears() {
		var a = stores.save(new Store(null, "A", null, null)).id();
		managerStores.replaceStoreIds(manager, Set.of(a));

		managerStores.replaceStoreIds(manager, Set.of());

		assertThat(managerStores.findStoreIds(manager)).isEmpty();
	}

	@Test
	void deletingTheStoreCascades() {
		var a = stores.save(new Store(null, "A", null, null));
		managerStores.replaceStoreIds(manager, Set.of(a.id()));

		jdbc.update("delete from stores where id = ?", a.id());

		assertThat(managerStores.findStoreIds(manager)).isEmpty();
	}

	@Test
	void replacingWithAlreadyPresentRowsIsIdempotent() {
		var a = stores.save(new Store(null, "A", null, null)).id();

		managerStores.replaceStoreIds(manager, Set.of(a));
		managerStores.replaceStoreIds(manager, Set.of(a));

		assertThat(managerStores.findStoreIds(manager)).containsExactly(a);
		assertThat(jdbc.queryForObject("select created_by from manager_stores", String.class)).isEqualTo("system");
	}

}
