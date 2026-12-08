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
import com.frcalderon.shiftplanner.week.domain.event.WeekPublishedEvent;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import({ FixedClockConfig.class, WeekPublishedEventIT.Listeners.class })
class WeekPublishedEventIT {

	private static final String PUBLISH_URI = "/api/v1/stores/{storeId}/weeks/{year}/{week}/publish";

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
		plan = fixtures.threeEmployees(storeId, 2026, 50);
	}

	@Test
	void afterCommitListenerReceivesTheEventOnceWithTheRecipientsAndSeesTheCommittedPublication() {
		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isCreated();

		assertThat(listeners.afterCommit).hasSize(1);
		var event = listeners.afterCommit.getFirst();
		assertThat(event.storeId()).isEqualTo(UUID.fromString(storeId));
		assertThat(event.week().year()).isEqualTo(2026);
		assertThat(event.week().week()).isEqualTo(50);
		assertThat(event.recipients()).extracting(WeekPublishedEvent.Recipient::firstTime).containsOnly(true);
		assertThat(event.recipients()).extracting(WeekPublishedEvent.Recipient::employeeId)
				.containsExactlyInAnyOrder(UUID.fromString(plan[0].employeeId()), UUID.fromString(plan[1].employeeId()),
						UUID.fromString(plan[2].employeeId()));
		assertThat(event.recipients()).extracting(WeekPublishedEvent.Recipient::kind)
				.containsOnly(WeekPublishedEvent.Kind.SCHEDULE);
		var ana = event.recipients().stream().filter(r -> r.employeeId().toString().equals(plan[0].employeeId()))
				.findFirst().orElseThrow();
		assertThat(ana.published().shifts()).hasSize(3);
		assertThat(ana.hours().plannedHours()).isEqualByComparingTo("12.00");
		assertThat(event.publicationId().toString()).isEqualTo(
				jdbc.queryForObject("select id::text from week_publications", String.class));
		assertThat(listeners.publicationsVisibleToAnotherConnection).containsExactly(1);
	}

	@Test
	void conflictsAndRepublishingWithoutChangesDeliverNoEvent() {
		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isCreated();
		listeners.reset();

		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isCreated();
		client.post().uri(PUBLISH_URI, storeId, 2026, 43).exchange().expectStatus().isEqualTo(409);
		client.post().uri(PUBLISH_URI, storeId, 2026, 51).exchange().expectStatus().isEqualTo(409);

		assertThat(listeners.seenInTransaction).isEmpty();
		assertThat(listeners.afterCommit).isEmpty();
	}

	@Test
	void aRemovedRecipientOfARepublicationIsNotFirstTime() {
		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isCreated();
		listeners.reset();
		jdbc.update("delete from weekly_assignments where id = ?::uuid", plan[2].id());

		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().isCreated();

		assertThat(listeners.afterCommit).hasSize(1);
		assertThat(listeners.afterCommit.getFirst().recipients()).singleElement().satisfies(recipient -> {
			assertThat(recipient.employeeId().toString()).isEqualTo(plan[2].employeeId());
			assertThat(recipient.kind()).isEqualTo(WeekPublishedEvent.Kind.NO_SHIFTS);
			assertThat(recipient.firstTime()).isFalse();
			assertThat(recipient.published()).isNull();
		});
	}

	@Test
	void rollbackAfterPublishingDeliversNoEventAndPersistsNothing() {
		listeners.failOnEvent.set(true);

		client.post().uri(PUBLISH_URI, storeId, 2026, 50).exchange().expectStatus().is5xxServerError();

		assertThat(listeners.seenInTransaction).hasSize(1);
		assertThat(listeners.afterCommit).isEmpty();
		assertThat(jdbc.queryForObject("select count(*) from week_publications", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select count(*) from week_publication_employees", Integer.class)).isZero();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Listeners {

		final List<WeekPublishedEvent> seenInTransaction = new CopyOnWriteArrayList<>();
		final List<WeekPublishedEvent> afterCommit = new CopyOnWriteArrayList<>();
		final List<Integer> publicationsVisibleToAnotherConnection = new CopyOnWriteArrayList<>();
		final AtomicBoolean failOnEvent = new AtomicBoolean();

		private final JdbcTemplate jdbc;

		Listeners(JdbcTemplate jdbc) {
			this.jdbc = jdbc;
		}

		void reset() {
			seenInTransaction.clear();
			afterCommit.clear();
			publicationsVisibleToAnotherConnection.clear();
			failOnEvent.set(false);
		}

		@EventListener
		void inTransaction(WeekPublishedEvent event) {
			seenInTransaction.add(event);
			if (failOnEvent.get()) {
				throw new IllegalStateException("boom");
			}
		}

		@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
		void afterCommit(WeekPublishedEvent event) throws Exception {
			afterCommit.add(event);
			try (var executor = Executors.newSingleThreadExecutor()) {
				publicationsVisibleToAnotherConnection.add(executor
						.submit(() -> jdbc.queryForObject("select count(*) from week_publications", Integer.class))
						.get());
			}
		}

	}

}
