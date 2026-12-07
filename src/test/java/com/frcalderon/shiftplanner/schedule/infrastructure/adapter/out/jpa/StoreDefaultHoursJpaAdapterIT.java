package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StoreDefaultHoursJpaAdapterIT {

	@Autowired
	private StoreDefaultHoursJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transaction;

	private UUID storeId;
	private UUID otherStoreId;

	@BeforeEach
	void cleanAndCreateStores() {
		jdbc.execute("truncate table stores cascade");
		storeId = insertStore("Adapter IT one");
		otherStoreId = insertStore("Adapter IT two");
	}

	private UUID insertStore(String name) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, ?, 'test', 'test')", id, name);
		return id;
	}

	private static WeeklyHours week(LocalTime opensAt, LocalTime closesAt) {
		return new WeeklyHours(Arrays.stream(DayOfWeek.values()).map(d -> d == DayOfWeek.SUNDAY
				? DayHours.closed(d) : DayHours.open(d, opensAt, closesAt)).toList());
	}

	private void replace(UUID id, WeeklyHours hours) {
		transaction.executeWithoutResult(status -> adapter.replace(id, hours));
	}

	@Test
	void findsNothingWhenNotConfigured() {
		assertThat(adapter.findByStoreId(storeId)).isEmpty();
	}

	@Test
	void replaceInsertsThenOverwritesSevenRows() {
		var first = week(LocalTime.of(9, 0), LocalTime.of(18, 0));
		var second = week(LocalTime.of(10, 15), LocalTime.of(23, 45));

		replace(storeId, first);
		assertThat(adapter.findByStoreId(storeId)).contains(first);

		replace(storeId, second);
		assertThat(adapter.findByStoreId(storeId)).contains(second);
		assertThat(jdbc.queryForObject("select count(*) from store_default_hours where store_id = ?", Integer.class,
				storeId)).isEqualTo(7);
	}

	@Test
	void storesAreIsolated() {
		var hours = week(LocalTime.of(9, 0), LocalTime.of(18, 0));
		replace(storeId, hours);

		assertThat(adapter.findByStoreId(otherStoreId)).isEmpty();
		replace(otherStoreId, WeeklyHours.allClosed());
		assertThat(adapter.findByStoreId(storeId)).contains(hours);
		assertThat(adapter.findByStoreId(otherStoreId)).contains(WeeklyHours.allClosed());
	}

	@Test
	void deletingTheStoreCascadesToItsHours() {
		replace(storeId, week(LocalTime.of(9, 0), LocalTime.of(18, 0)));
		replace(otherStoreId, week(LocalTime.of(9, 0), LocalTime.of(18, 0)));

		jdbc.update("delete from stores where id = ?", storeId);

		assertThat(jdbc.queryForObject("select count(*) from store_default_hours where store_id = ?", Integer.class,
				storeId)).isZero();
		assertThat(adapter.findByStoreId(otherStoreId)).isPresent();
	}

	@Test
	void databaseRejectsInvalidRows() {
		assertRejected("8, false, '09:00', '18:00'");
		assertRejected("1, false, null, null");
		assertRejected("1, false, '09:00', null");
		assertRejected("1, true, '09:00', '18:00'");
		assertRejected("1, false, '18:00', '09:00'");
		assertRejected("1, false, '09:00', '09:00'");
		assertRejected("1, false, '09:07', '18:00'");
		assertRejected("1, false, '09:00', '18:00:30'");
		assertThatThrownBy(() -> jdbc.update(
				"insert into store_default_hours (store_id, day_of_week, closed) values (?, 1, true)", UUID.randomUUID()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private void assertRejected(String values) {
		assertThatThrownBy(() -> jdbc.update("insert into store_default_hours "
				+ "(store_id, day_of_week, closed, opens_at, closes_at) values (?, " + values + ")", storeId))
				.as(values).isInstanceOf(DataIntegrityViolationException.class);
	}

}
