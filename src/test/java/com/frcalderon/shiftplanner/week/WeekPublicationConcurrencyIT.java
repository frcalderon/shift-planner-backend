package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.UUID;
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
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(FixedClockConfig.class)
class WeekPublicationConcurrencyIT {

	private static final String PUBLISH_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/publish";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private WeekLockGuard guard;

	@Autowired
	private WeekClosureRepository closures;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private TransactionTemplate tx;
	private String storeId;
	private WeekFixtures.Assignment[] plan;

	@BeforeEach
	void cleanAndCreateWeek() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		var fixtures = new WeekFixtures(client);
		tx = new TransactionTemplate(transactionManager);
		jdbc.execute("truncate table stores, employees cascade");
		storeId = fixtures.store("Centro");
		plan = fixtures.threeEmployees(storeId, 2026, 50);
	}

	@Test
	void parallelPublicationsAreSerializedAndOnlyOneNotifies() throws Exception {
		var holdsLock = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		var bodies = new ArrayList<String>();
		try (var executor = Executors.newFixedThreadPool(3)) {
			var holder = executor.submit(() -> tx.executeWithoutResult(status -> {
				closures.lockExclusive(UUID.fromString(storeId), new IsoWeek(2026, 50));
				holdsLock.countDown();
				await(release);
			}));
			assertThat(holdsLock.await(10, TimeUnit.SECONDS)).isTrue();

			var futures = new ArrayList<java.util.concurrent.Future<String>>();
			for (int i = 0; i < 2; i++) {
				futures.add(executor.submit(() -> {
					var result = client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().returnResult();
					assertThat(result.getStatus().value()).isEqualTo(201);
					return new String(result.getResponseBodyContent());
				}));
			}
			awaitAdvisoryLockWaiters(2);

			release.countDown();
			holder.get(10, TimeUnit.SECONDS);
			for (var future : futures) {
				bodies.add(future.get(60, TimeUnit.SECONDS));
			}
		}

		var withNotified = bodies.stream().filter(b -> !b.contains("\"notifiedEmployeeIds\":[]")).toList();
		var withNobody = bodies.stream().filter(b -> b.contains("\"notifiedEmployeeIds\":[]")).toList();
		assertThat(withNotified).hasSize(1);
		assertThat(withNobody).hasSize(1);
		assertThat(withNotified.getFirst()).contains(plan[0].employeeId(), plan[1].employeeId(), plan[2].employeeId());
		assertThat(count("week_publications")).isEqualTo(1);
		assertThat(count("week_publication_employees")).isEqualTo(3);
	}

	@Test
	void anEditHoldingTheWeekLockDelaysThePublicationWhichIncludesIt() throws Exception {
		var editorHoldsLock = new CountDownLatch(1);
		var commitEditor = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var editor = executor.submit(() -> tx.executeWithoutResult(status -> {
				guard.ensureOpen(UUID.fromString(storeId), new IsoWeek(2026, 50));
				jdbc.update("update weekly_assignments set contracted_hours = 2 where id = ?::uuid", plan[0].id());
				editorHoldsLock.countDown();
				await(commitEditor);
			}));
			assertThat(editorHoldsLock.await(10, TimeUnit.SECONDS)).isTrue();

			var publication = executor.submit(() -> client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange()
					.returnResult());
			assertThatThrownBy(() -> publication.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
			awaitAdvisoryLockWaiters(1);

			commitEditor.countDown();
			editor.get(10, TimeUnit.SECONDS);
			var result = publication.get(30, TimeUnit.SECONDS);

			assertThat(result.getStatus().value()).isEqualTo(201);
		}
		assertThat(jdbc.queryForObject(
				"select contracted_hours::text from week_publication_employees where employee_id = ?::uuid",
				String.class, plan[0].employeeId())).isEqualTo("2.00");
	}

	private void awaitAdvisoryLockWaiters(int expected) throws InterruptedException {
		var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (System.nanoTime() < deadline) {
			var waiting = jdbc.queryForObject(
					"select count(*) from pg_locks where locktype = 'advisory' and not granted", Integer.class);
			if (waiting != null && waiting >= expected) {
				return;
			}
			Thread.sleep(50);
		}
		throw new AssertionError("the publications are not waiting on the advisory lock");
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

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

}
