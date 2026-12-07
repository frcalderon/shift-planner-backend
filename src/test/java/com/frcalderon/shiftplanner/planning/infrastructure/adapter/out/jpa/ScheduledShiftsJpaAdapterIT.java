package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.schedule.domain.ScheduledShift;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ScheduledShiftsJpaAdapterIT {

	@Autowired
	private ScheduledShiftsJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID storeId;
	private UUID otherStoreId;
	private UUID employeeId;

	@BeforeEach
	void clean() {
		jdbc.execute("truncate table stores, employees cascade");
		storeId = insertStore("Scheduled one");
		otherStoreId = insertStore("Scheduled two");
		employeeId = UUID.randomUUID();
		jdbc.update("""
				insert into employees (id, name, email, default_contracted_hours, created_by, updated_by)
				values (?, 'Ana', 'ana@example.com', 40, 'test', 'test')""", employeeId);
	}

	private UUID insertStore(String name) {
		var id = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, ?, 'test', 'test')", id, name);
		return id;
	}

	private UUID shift(UUID store, int year, int week, int day, String start, String end) {
		jdbc.update("""
				insert into weekly_assignments (id, store_id, employee_id, iso_year, week_number, contracted_hours,
				created_by, updated_by) values (?, ?, ?, ?, ?, 10, 'test', 'test')
				on conflict do nothing""", UUID.randomUUID(), store, employeeId, year, week);
		var assignmentId = jdbc.queryForObject("""
				select id from weekly_assignments where store_id = ? and employee_id = ? and iso_year = ?
				and week_number = ?""", UUID.class, store, employeeId, year, week);
		var id = UUID.randomUUID();
		jdbc.update("""
				insert into shifts (id, assignment_id, day_of_week, start_time, end_time, created_by, updated_by)
				values (?, ?, ?, ?::time, ?::time, 'test', 'test')""", id, assignmentId, day, start, end);
		return id;
	}

	@Test
	void findByStoreFromWeekReturnsOnlyThatStoreFromTheWeekOnOrderedByWeekDayAndStart() {
		var past = shift(storeId, 2026, 42, 1, "09:00", "13:00");
		var lateOnMonday = shift(storeId, 2026, 43, 1, "15:00", "19:00");
		var earlyOnMonday = shift(storeId, 2026, 43, 1, "09:00", "13:00");
		var nextYear = shift(storeId, 2027, 1, 3, "10:15", "12:45");
		var tuesday = shift(storeId, 2026, 43, 2, "09:00", "13:00");
		shift(otherStoreId, 2026, 43, 1, "09:00", "13:00");

		var found = adapter.findByStoreFromWeek(storeId, new IsoWeek(2026, 43));

		assertThat(found).extracting(ScheduledShift::shiftId)
				.containsExactly(earlyOnMonday, lateOnMonday, tuesday, nextYear).doesNotContain(past);
		assertThat(found.get(3)).isEqualTo(new ScheduledShift(nextYear, new IsoWeek(2027, 1), DayOfWeek.WEDNESDAY,
				LocalTime.of(10, 15), LocalTime.of(12, 45)));
	}

	@Test
	void findByStoreAndWeekReturnsOnlyThatWeekOfThatStore() {
		var mine = shift(storeId, 2026, 43, 5, "09:00", "13:00");
		shift(storeId, 2026, 44, 5, "09:00", "13:00");
		shift(otherStoreId, 2026, 43, 5, "09:00", "13:00");

		assertThat(adapter.findByStoreAndWeek(storeId, new IsoWeek(2026, 43))).extracting(ScheduledShift::shiftId)
				.containsExactly(mine);
		assertThat(adapter.findByStoreAndWeek(storeId, new IsoWeek(2026, 45))).isEmpty();
	}

}
