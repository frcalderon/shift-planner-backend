package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;
import com.frcalderon.shiftplanner.week.domain.PublishedShift;
import com.frcalderon.shiftplanner.week.domain.WeekPublication;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WeekPublicationJpaAdapterIT {

	@Autowired
	private WeekPublicationJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private UUID storeId;
	private final IsoWeek week = new IsoWeek(2099, 20);
	private final UUID kept = UUID.randomUUID();
	private final UUID changed = UUID.randomUUID();
	private final UUID dropped = UUID.randomUUID();
	private final UUID added = UUID.randomUUID();

	@BeforeEach
	void cleanAndCreateStoreAndEmployees() {
		jdbc.execute("truncate table stores, employees cascade");
		storeId = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, 'Publication IT', 'test', 'test')",
				storeId);
		for (var employee : List.of(kept, changed, dropped, added)) {
			jdbc.update("""
					insert into employees (id, name, email, default_contracted_hours, created_by, updated_by)
					values (?, ?, ?, 8, 'test', 'test')""", employee, "E" + employee, employee + "@example.com");
		}
	}

	@Test
	void savesAndReadsTheSnapshot() {
		var saved = save(new WeekPublication(null, storeId, week, Instant.parse("2099-05-10T09:00:00Z"), "admin",
				List.of(employee(kept, "8", shift(1, 9, 13)), employee(changed, "10", shift(2, 9, 13), shift(3, 9, 13)),
						employee(dropped, "6"))));

		assertThat(saved.id()).isNotNull();
		assertThat(find(week)).contains(saved);
		assertThat(find(new IsoWeek(2099, 21))).isEmpty();
	}

	@Test
	void replacingTheSnapshotKeepsChangesAndDropsRowsWithoutPrimaryKeyCollisions() {
		var first = save(new WeekPublication(null, storeId, week, Instant.parse("2099-05-10T09:00:00Z"), "admin",
				List.of(employee(kept, "8", shift(1, 9, 13)), employee(changed, "10", shift(2, 9, 13), shift(3, 9, 13)),
						employee(dropped, "6"))));

		var kept2 = employee(kept, "8", shift(1, 9, 13));
		var changed2 = employee(changed, "12.5", shift(2, 10, 14));
		var added2 = employee(added, "4", shift(5, 9, 12));
		var second = save(new WeekPublication(first.id(), storeId, week, Instant.parse("2099-05-11T09:00:00Z"),
				"manager", List.of(kept2, changed2, added2)));

		assertThat(second.id()).isEqualTo(first.id());
		var reloaded = find(week).orElseThrow();
		assertThat(reloaded.publishedBy()).isEqualTo("manager");
		assertThat(reloaded.employees()).containsExactlyInAnyOrder(kept2, changed2, added2);
		assertThat(jdbc.queryForObject("select count(*) from week_publications", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from week_publication_employees", Integer.class)).isEqualTo(3);
	}

	private WeekPublication save(WeekPublication publication) {
		return new TransactionTemplate(transactionManager).execute(status -> adapter.save(publication));
	}

	// the adapter is called from transactional use cases, so the lazy collection is used inside one
	private Optional<WeekPublication> find(IsoWeek week) {
		return new TransactionTemplate(transactionManager).execute(status -> adapter.find(storeId, week));
	}

	private static PublishedEmployee employee(UUID id, String hours, PublishedShift... shifts) {
		return new PublishedEmployee(id, new BigDecimal(hours), List.of(shifts));
	}

	private static PublishedShift shift(int day, int from, int to) {
		return new PublishedShift(DayOfWeek.of(day), LocalTime.of(from, 0), LocalTime.of(to, 0));
	}

}
