package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WeekLockGuardJpaAdapterIT {

	@Autowired
	private WeekLockGuard guard;

	@Autowired
	private WeekClosureRepository closures;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private TransactionTemplate tx;
	private UUID storeId;
	private final IsoWeek week = new IsoWeek(2026, 43);

	@BeforeEach
	void cleanAndCreateStore() {
		tx = new TransactionTemplate(transactionManager);
		jdbc.execute("truncate table stores, employees cascade");
		storeId = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, 'Guard IT', 'test', 'test')",
				storeId);
	}

	private void closeWeek(IsoWeek w) {
		jdbc.update("insert into week_closures (id, store_id, iso_year, week_number, closed_at, closed_by) "
				+ "values (?, ?, ?, ?, now(), 'test')", UUID.randomUUID(), storeId, w.year(), w.week());
	}

	@Test
	void requiresAnOngoingTransaction() {
		assertThatThrownBy(() -> guard.ensureOpen(storeId, week)).isInstanceOf(IllegalTransactionStateException.class);
	}

	@Test
	void anOpenWeekPassesAndAClosedWeekIsRejectedWithItsIdentity() {
		closeWeek(new IsoWeek(2026, 44));

		tx.executeWithoutResult(status -> guard.ensureOpen(storeId, week));
		tx.executeWithoutResult(status -> guard.ensureOpen(UUID.randomUUID(), new IsoWeek(2026, 44)));
		assertThatThrownBy(() -> tx.executeWithoutResult(status -> guard.ensureOpen(storeId, new IsoWeek(2026, 44))))
				.isInstanceOfSatisfying(WeekClosedException.class, ex -> {
					assertThat(ex.code()).isEqualTo("WEEK_CLOSED");
					assertThat(ex.properties()).containsEntry("storeId", storeId).containsEntry("year", 2026)
							.containsEntry("week", 44);
				});
	}

	@Test
	void closedWeeksReturnsOnlyTheClosedOnesOfThatStoreWithoutNeedingATransaction() {
		closeWeek(new IsoWeek(2026, 44));
		closeWeek(new IsoWeek(2025, 52));
		closeWeek(new IsoWeek(2026, 10));

		assertThat(guard.closedWeeks(storeId, List.of(week, new IsoWeek(2026, 44), new IsoWeek(2025, 52))))
				.containsExactlyInAnyOrder(new IsoWeek(2026, 44), new IsoWeek(2025, 52));
		assertThat(guard.closedWeeks(UUID.randomUUID(), List.of(new IsoWeek(2026, 44)))).isEmpty();
		assertThat(guard.closedWeeks(storeId, List.of())).isEmpty();
	}

	@Test
	void sharedLocksOfTheSameWeekAreCompatibleButBlockTheExclusiveLockOfTheClosure() throws Exception {
		var firstHoldsLock = new CountDownLatch(1);
		var releaseFirst = new CountDownLatch(1);
		var closureLockAcquired = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(3)) {
			var first = executor.submit(() -> tx.executeWithoutResult(status -> {
				guard.ensureOpen(storeId, week);
				firstHoldsLock.countDown();
				await(releaseFirst);
			}));
			assertThat(firstHoldsLock.await(10, TimeUnit.SECONDS)).isTrue();

			// another editor of the same week is not blocked by the first one
			executor.submit(() -> tx.executeWithoutResult(status -> guard.ensureOpen(storeId, week)))
					.get(10, TimeUnit.SECONDS);

			var closure = executor.submit(() -> tx.executeWithoutResult(status -> {
				closures.lockExclusive(storeId, week);
				closureLockAcquired.countDown();
			}));
			assertThat(closureLockAcquired.await(1, TimeUnit.SECONDS)).isFalse();
			assertThatThrownBy(() -> closure.get(100, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);

			releaseFirst.countDown();
			first.get(10, TimeUnit.SECONDS);
			closure.get(10, TimeUnit.SECONDS);
			assertThat(closureLockAcquired.getCount()).isZero();
		}
	}

	@Test
	void editorsOfAnotherWeekOrStoreAreNotBlockedByTheClosureLock() throws Exception {
		var holds = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var closure = executor.submit(() -> tx.executeWithoutResult(status -> {
				closures.lockExclusive(storeId, week);
				holds.countDown();
				await(release);
			}));
			assertThat(holds.await(10, TimeUnit.SECONDS)).isTrue();

			executor.submit(() -> tx.executeWithoutResult(status -> guard.ensureOpen(storeId, new IsoWeek(2026, 44))))
					.get(10, TimeUnit.SECONDS);
			executor.submit(() -> tx.executeWithoutResult(status -> guard.ensureOpen(UUID.randomUUID(), week)))
					.get(10, TimeUnit.SECONDS);

			release.countDown();
			closure.get(10, TimeUnit.SECONDS);
		}
	}

	private static void await(CountDownLatch latch) {
		try {
			assertThat(latch.await(30, TimeUnit.SECONDS)).isTrue();
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

}
