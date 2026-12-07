package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;
import com.frcalderon.shiftplanner.week.domain.event.WeekClosedEvent;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import({ FixedClockConfig.class, WeekClosedEventIT.Listeners.class })
class WeekClosedEventIT {

	private static final String CLOSE_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/close";

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private Listeners listeners;

	private String storeId;
	private WeekFixtures.Assignment[] plan;

	@BeforeEach
	void cleanAndCreateWeek() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
		var fixtures = new WeekFixtures(client);
		jdbc.execute("truncate table stores, employees cascade");
		listeners.reset();
		storeId = fixtures.store("Centro");
		plan = fixtures.threeEmployees(storeId, 2026, 43);
	}

	@Test
	void afterCommitListenerReceivesTheEventOnceAndSeesTheCommittedClosure() {
		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isCreated();

		assertThat(listeners.afterCommit).hasSize(1);
		var event = listeners.afterCommit.getFirst();
		assertThat(event.storeId()).isEqualTo(UUID.fromString(storeId));
		assertThat(event.week().year()).isEqualTo(2026);
		assertThat(event.week().week()).isEqualTo(43);
		assertThat(event.entries()).hasSize(3);
		assertThat(event.entries()).extracting(WeekClosedEvent.Entry::assignmentId)
				.containsExactlyInAnyOrder(UUID.fromString(plan[0].id()), UUID.fromString(plan[1].id()),
						UUID.fromString(plan[2].id()));
		assertThat(event.entries().stream().filter(e -> e.movementId() == null)).hasSize(1);
		assertThat(event.entries().stream().filter(e -> e.employeeId().toString().equals(plan[2].employeeId()))
				.findFirst().orElseThrow().movementId()).isNull();
		assertThat(listeners.closuresVisibleToAnotherConnection).containsExactly(1);
	}

	@Test
	void conflictsDeliverNoEvent() {
		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isCreated();
		listeners.reset();

		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().isEqualTo(409);
		client.post().uri(CLOSE_URI, storeId, 2026, 50).exchange().expectStatus().isEqualTo(409);

		assertThat(listeners.afterCommit).isEmpty();
	}

	@Test
	void rollbackAfterPublishingDeliversNoEventAndPersistsNothing() {
		listeners.failOnEvent.set(true);

		client.post().uri(CLOSE_URI, storeId, 2026, 43).exchange().expectStatus().is5xxServerError();

		assertThat(listeners.seenInTransaction).hasSize(1);
		assertThat(listeners.afterCommit).isEmpty();
		assertThat(jdbc.queryForObject("select count(*) from week_closures", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isZero();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Listeners {

		final List<WeekClosedEvent> seenInTransaction = new CopyOnWriteArrayList<>();
		final List<WeekClosedEvent> afterCommit = new CopyOnWriteArrayList<>();
		final List<Integer> closuresVisibleToAnotherConnection = new CopyOnWriteArrayList<>();
		final AtomicBoolean failOnEvent = new AtomicBoolean();

		private final JdbcTemplate jdbc;

		Listeners(JdbcTemplate jdbc) {
			this.jdbc = jdbc;
		}

		void reset() {
			seenInTransaction.clear();
			afterCommit.clear();
			closuresVisibleToAnotherConnection.clear();
			failOnEvent.set(false);
		}

		@EventListener
		void inTransaction(WeekClosedEvent event) {
			seenInTransaction.add(event);
			if (failOnEvent.get()) {
				throw new IllegalStateException("boom");
			}
		}

		@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
		void afterCommit(WeekClosedEvent event) throws Exception {
			afterCommit.add(event);
			try (var executor = Executors.newSingleThreadExecutor()) {
				closuresVisibleToAnotherConnection.add(executor
						.submit(() -> jdbc.queryForObject("select count(*) from week_closures", Integer.class)).get());
			}
		}

	}

}
