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
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StoreScheduleJpaAdapterIT {

	@Autowired
	private StoreScheduleJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transaction;

	private UUID storeId;
	private UUID otherStoreId;
	private final IsoWeek week = new IsoWeek(2026, 43);

	@BeforeEach
	void cleanAndCreateStores() {
		jdbc.execute("truncate table stores cascade");
		storeId = insertStore("Schedule IT one");
		otherStoreId = insertStore("Schedule IT two");
	}

	private UUID insertStore(String name) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, ?, 'test', 'test')", id, name);
		return id;
	}

	private static WeeklyHours hours(LocalTime opensAt, LocalTime closesAt) {
		return new WeeklyHours(Arrays.stream(DayOfWeek.values()).map(d -> d == DayOfWeek.SUNDAY
				? DayHours.closed(d) : DayHours.open(d, opensAt, closesAt)).toList());
	}

	private void replace(UUID id, IsoWeek w, WeeklyHours h) {
		transaction.executeWithoutResult(status -> adapter.replace(id, w, h));
	}

	private boolean delete(UUID id, IsoWeek w) {
		return transaction.execute(status -> adapter.delete(id, w));
	}

	@Test
	void findsNothingWithoutOverride() {
		assertThat(adapter.find(storeId, week)).isEmpty();
	}

	@Test
	void replaceInsertsThenOverwrites() {
		var first = hours(LocalTime.of(9, 0), LocalTime.of(18, 0));
		var second = hours(LocalTime.of(10, 15), LocalTime.of(23, 45));

		replace(storeId, week, first);
		assertThat(adapter.find(storeId, week)).contains(first);
		replace(storeId, week, second);
		assertThat(adapter.find(storeId, week)).contains(second);
		assertThat(jdbc.queryForObject("select count(*) from store_schedules where store_id = ?", Integer.class,
				storeId)).isEqualTo(7);
	}

	@Test
	void overridesAreIndependentByStoreWeekAndYear() {
		var base = hours(LocalTime.of(9, 0), LocalTime.of(18, 0));
		replace(storeId, week, base);

		assertThat(adapter.find(otherStoreId, week)).isEmpty();
		assertThat(adapter.find(storeId, new IsoWeek(2026, 44))).isEmpty();
		assertThat(adapter.find(storeId, new IsoWeek(2025, 43))).isEmpty();

		var other = hours(LocalTime.of(8, 0), LocalTime.of(12, 0));
		replace(storeId, new IsoWeek(2025, 43), other);
		assertThat(adapter.find(storeId, week)).contains(base);
		assertThat(adapter.find(storeId, new IsoWeek(2025, 43))).contains(other);
	}

	@Test
	void deleteRemovesOnlyThatWeekAndReportsWhetherItExisted() {
		replace(storeId, week, hours(LocalTime.of(9, 0), LocalTime.of(18, 0)));
		replace(storeId, new IsoWeek(2026, 44), hours(LocalTime.of(9, 0), LocalTime.of(18, 0)));

		assertThat(delete(storeId, week)).isTrue();
		assertThat(delete(storeId, week)).isFalse();
		assertThat(adapter.find(storeId, week)).isEmpty();
		assertThat(adapter.find(storeId, new IsoWeek(2026, 44))).isPresent();
	}

	@Test
	void deletingTheStoreCascades() {
		replace(storeId, week, hours(LocalTime.of(9, 0), LocalTime.of(18, 0)));
		replace(otherStoreId, week, hours(LocalTime.of(9, 0), LocalTime.of(18, 0)));

		jdbc.update("delete from stores where id = ?", storeId);

		assertThat(jdbc.queryForObject("select count(*) from store_schedules where store_id = ?", Integer.class,
				storeId)).isZero();
		assertThat(adapter.find(otherStoreId, week)).isPresent();
	}

	@Test
	void databaseRejectsInvalidRows() {
		assertRejected("2026, 0, 1, false, '09:00', '18:00'");
		assertRejected("2026, 54, 1, false, '09:00', '18:00'");
		assertRejected("2026, 43, 8, false, '09:00', '18:00'");
		assertRejected("2026, 43, 1, false, null, null");
		assertRejected("2026, 43, 1, true, '09:00', '18:00'");
		assertRejected("2026, 43, 1, false, '18:00', '09:00'");
		assertRejected("2026, 43, 1, false, '09:07', '18:00'");
		assertRejected("2026, 43, 1, false, '09:00', '18:00:30'");
	}

	private void assertRejected(String values) {
		assertThatThrownBy(() -> jdbc.update("insert into store_schedules "
				+ "(store_id, iso_year, week_number, day_of_week, closed, opens_at, closes_at) values (?, " + values + ")",
				storeId)).as(values).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void findOverrideWeeksFromReturnsThatStoreWeeksFromTheGivenOne() {
		replace(storeId, new IsoWeek(2026, 42), hours(LocalTime.of(9, 0), LocalTime.of(18, 0)));
		replace(storeId, new IsoWeek(2026, 43), hours(LocalTime.of(9, 0), LocalTime.of(18, 0)));
		replace(storeId, new IsoWeek(2027, 1), hours(LocalTime.of(9, 0), LocalTime.of(18, 0)));
		replace(otherStoreId, new IsoWeek(2026, 44), hours(LocalTime.of(9, 0), LocalTime.of(18, 0)));

		assertThat(adapter.findOverrideWeeksFrom(storeId, week)).containsExactlyInAnyOrder(week, new IsoWeek(2027, 1));
		assertThat(adapter.findOverrideWeeksFrom(storeId, new IsoWeek(2027, 2))).isEmpty();
	}

}
