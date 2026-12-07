package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(FixedClockConfig.class)
class WeekLockConcurrencyIT {

	private static final String CLOSE_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/close";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private WeekLockGuard guard;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private TransactionTemplate tx;
	private String storeId;
	private WeekFixtures.Assignment ana;

	@BeforeEach
	void cleanAndCreateWeek() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		var fixtures = new WeekFixtures(client);
		tx = new TransactionTemplate(transactionManager);
		jdbc.execute("truncate table stores, employees cascade");
		storeId = fixtures.store("Centro");
		ana = fixtures.assignment(storeId, "Ana", "8", 2026, 43);
		fixtures.shift(ana, 1, "09:00", "13:00");
	}

	@Test
	void anEditHoldingTheWeekLockDelaysTheClosureAndIsConsolidatedByIt() throws Exception {
		var editorHoldsLock = new CountDownLatch(1);
		var commitEditor = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var editor = executor.submit(() -> tx.executeWithoutResult(status -> {
				guard.ensureOpen(java.util.UUID.fromString(storeId), new IsoWeek(2026, 43));
				jdbc.update("update weekly_assignments set contracted_hours = 2 where id = ?::uuid", ana.id());
				editorHoldsLock.countDown();
				await(commitEditor);
			}));
			assertThat(editorHoldsLock.await(10, TimeUnit.SECONDS)).isTrue();

			var closure = executor.submit(() -> client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange()
					.returnResult());
			assertThatThrownBy(() -> closure.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
			awaitAdvisoryLockWaiter();

			commitEditor.countDown();
			editor.get(10, TimeUnit.SECONDS);
			var result = closure.get(30, TimeUnit.SECONDS);

			assertThat(result.getStatus().value()).isEqualTo(201);
			// planned 4.00 against the 2.00 contracted committed by the edit gives +2.00 (the old 8.00 would give -4.00)
			assertThat(new String(result.getResponseBodyContent())).contains("\"hours\":2.00");
		}
	}

	@Test
	void anEditAfterTheClosureCommitsIsRejected() {
		new WeekFixtures(client).close(storeId, 2026, 43);

		assertThatThrownBy(() -> tx.executeWithoutResult(
				status -> guard.ensureOpen(java.util.UUID.fromString(storeId), new IsoWeek(2026, 43))))
				.isInstanceOf(WeekClosedException.class);
	}

	private void awaitAdvisoryLockWaiter() throws InterruptedException {
		var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (System.nanoTime() < deadline) {
			var waiting = jdbc.queryForObject(
					"select count(*) from pg_locks where locktype = 'advisory' and not granted", Integer.class);
			if (waiting != null && waiting > 0) {
				return;
			}
			Thread.sleep(50);
		}
		throw new AssertionError("the closure is not waiting on the advisory lock");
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
