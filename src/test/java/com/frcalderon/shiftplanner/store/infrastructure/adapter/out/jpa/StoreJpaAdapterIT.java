package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.function.Supplier;

import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.store.domain.Store;

import jakarta.persistence.EntityManagerFactory;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StoreJpaAdapterIT {

	@Autowired
	private StoreJpaAdapter adapter;

	@Autowired
	private StoreJpaRepository jpaRepository;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@BeforeEach
	void cleanStores() {
		jdbc.execute("truncate table stores cascade");
	}

	@Test
	void createsAndReadsStore() {
		Store created = adapter.save(newStore("Centro", "Calle 1"));

		assertThat(adapter.findById(created.id())).contains(created);
		assertThat(created.audit().version()).isZero();
	}

	@Test
	void createAssignsAVersion7Id() {
		Store created = adapter.save(newStore("Centro", "Calle 1"));

		assertThat(created.id()).isNotNull();
		assertThat(created.id().version()).isEqualTo(7);
	}

	@Test
	void createIssuesOnlyTheInsert() {
		var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			Store store = newStore("Centro", null);
			statistics.clear();

			adapter.save(store);

			assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
			assertThat(statistics.getEntityInsertCount()).isEqualTo(1);
			assertThat(statistics.getEntityLoadCount()).isZero();
		}
		finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	@Test
	void createFillsAuditFields() {
		Store created = adapter.save(newStore("Centro", null));

		assertThat(created.audit().createdBy()).isEqualTo("system");
		assertThat(created.audit().updatedBy()).isEqualTo("system");
		assertThat(created.audit().createdAt()).isNotNull().isEqualTo(created.audit().updatedAt());
		assertThat(adapter.findById(created.id())).get().extracting(Store::audit).isEqualTo(created.audit());
	}

	@Test
	void updateChangesUpdatedAtAndVersionButNotCreatedAt() {
		Store created = adapter.save(newStore("Centro", "Calle 1"));

		Store updated = inTransaction(() -> {
			Store loaded = adapter.findById(created.id()).orElseThrow();
			return adapter.save(with(loaded, "Norte", null));
		});

		assertThat(adapter.findById(created.id())).contains(updated);
		assertThat(updated.name()).isEqualTo("Norte");
		assertThat(updated.address()).isNull();
		assertThat(updated.audit().version()).isEqualTo(1);
		assertThat(updated.audit().createdAt()).isEqualTo(created.audit().createdAt());
		assertThat(updated.audit().createdBy()).isEqualTo("system");
		assertThat(updated.audit().updatedAt()).isAfterOrEqualTo(created.audit().updatedAt());
		assertThat(updated.audit().updatedBy()).isEqualTo("system");
	}

	@Test
	void updateWithoutChangesKeepsAuditAndVersion() {
		Store created = adapter.save(newStore("Centro", "Calle 1"));

		Store unchanged = inTransaction(() -> {
			Store loaded = adapter.findById(created.id()).orElseThrow();
			return adapter.save(with(loaded, "Centro", "Calle 1"));
		});

		assertThat(unchanged).isEqualTo(created);
	}

	@Test
	void saveWithAStaleVersionIsRejected() {
		Store original = adapter.save(newStore("Centro", null));
		Store current = adapter.save(with(original, "Norte", null));
		Store stale = with(original, "Sur", null);

		assertThatThrownBy(() -> adapter.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
		assertThatThrownBy(() -> inTransaction(() -> adapter.save(stale)))
				.isInstanceOf(OptimisticLockingFailureException.class);
		assertThatThrownBy(() -> inTransaction(() -> {
			adapter.findById(original.id());
			return adapter.save(stale);
		})).isInstanceOf(OptimisticLockingFailureException.class);
		assertThat(adapter.findById(original.id())).contains(current);
	}

	@Test
	void saveOfADeletedStoreIsRejectedInsteadOfReinserted() {
		Store created = adapter.save(newStore("Centro", null));
		adapter.delete(created);

		assertThatThrownBy(() -> adapter.save(with(created, "Norte", null)))
				.isInstanceOf(OptimisticLockingFailureException.class);
		assertThat(adapter.findById(created.id())).isEmpty();
	}

	@Test
	void savesAnExistingStoreOutsideAnyTransaction() {
		Store created = adapter.save(newStore("Centro", "Calle 1"));

		Store saved = adapter.save(with(created, "Norte", null));

		assertThat(saved.name()).isEqualTo("Norte");
		assertThat(saved.audit().version()).isEqualTo(1);
		assertThat(saved.audit().createdAt()).isEqualTo(created.audit().createdAt());
		assertThat(saved.audit().createdBy()).isEqualTo("system");
		assertThat(adapter.findById(created.id())).contains(saved);
	}

	@Test
	void concurrentUpdateDetectedAtFlushIsReportedAsOptimisticLockingFailure() {
		Store created = adapter.save(newStore("Centro", null));

		assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			Store loaded = adapter.findById(created.id()).orElseThrow();
			var otherTransaction = new TransactionTemplate(transactionManager);
			otherTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
			otherTransaction.executeWithoutResult(other -> jdbc.update(
					"update stores set name = 'Otro', version = version + 1 where id = ?", created.id()));
			adapter.save(with(loaded, "Norte", null));
		})).isInstanceOf(OptimisticLockingFailureException.class);

		assertThat(adapter.findById(created.id())).get().extracting(Store::name).isEqualTo("Otro");
	}

	@Test
	void deleteRemovesTheStore() {
		Store created = adapter.save(newStore("Centro", null));

		adapter.delete(created);

		assertThat(adapter.findById(created.id())).isEmpty();
	}

	@Test
	void deleteWithAStaleVersionIsRejectedAndKeepsTheRow() {
		Store original = adapter.save(newStore("Centro", null));
		Store current = adapter.save(with(original, "Norte", null));

		assertThatThrownBy(() -> adapter.delete(original)).isInstanceOf(OptimisticLockingFailureException.class);
		assertThatThrownBy(() -> inTransaction(() -> {
			adapter.delete(original);
			return null;
		})).isInstanceOf(OptimisticLockingFailureException.class);
		assertThat(adapter.findById(original.id())).contains(current);
	}

	@Test
	void deleteOfAnAlreadyDeletedStoreDoesNothing() {
		Store created = adapter.save(newStore("Centro", null));
		adapter.delete(created);

		adapter.delete(created);

		assertThat(adapter.findById(created.id())).isEmpty();
	}

	@Test
	void concurrentUpdateDetectedAtDeleteFlushIsReportedAsOptimisticLockingFailure() {
		Store created = adapter.save(newStore("Centro", null));

		assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			adapter.findById(created.id()).orElseThrow();
			var otherTransaction = new TransactionTemplate(transactionManager);
			otherTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
			otherTransaction.executeWithoutResult(other -> jdbc.update(
					"update stores set name = 'Otro', version = version + 1 where id = ?", created.id()));
			adapter.delete(created);
		})).isInstanceOf(OptimisticLockingFailureException.class);

		assertThat(adapter.findById(created.id())).get().extracting(Store::name).isEqualTo("Otro");
	}

	@Test
	void findsAllPagedOrderedByNameThenId() {
		adapter.save(newStore("Charlie", null));
		adapter.save(newStore("Alpha", null));
		adapter.save(newStore("Echo", null));
		adapter.save(newStore("Bravo", null));
		adapter.save(newStore("Delta", null));

		PageResult<Store> first = adapter.findAll(0, 2);
		PageResult<Store> last = adapter.findAll(2, 2);

		assertThat(first.content()).extracting(Store::name).containsExactly("Alpha", "Bravo");
		assertThat(first.totalElements()).isEqualTo(5);
		assertThat(first.totalPages()).isEqualTo(3);
		assertThat(last.content()).extracting(Store::name).containsExactly("Echo");
		assertThat(last.page()).isEqualTo(2);
	}

	@Test
	void findsAllBreaksNameTiesById() {
		for (int i = 0; i < 6; i++) {
			adapter.save(newStore("Same name", null));
		}

		List<String> ids = adapter.findAll(0, 10).content().stream()
				.map(store -> store.id().toString()).toList();

		assertThat(ids).hasSize(6).isSorted();
	}

	private static Store newStore(String name, String address) {
		return new Store(null, name, address, null);
	}

	private static Store with(Store store, String name, String address) {
		return new Store(store.id(), name, address, store.audit());
	}

	private <T> T inTransaction(Supplier<T> work) {
		return new TransactionTemplate(transactionManager).execute(status -> work.get());
	}

}
