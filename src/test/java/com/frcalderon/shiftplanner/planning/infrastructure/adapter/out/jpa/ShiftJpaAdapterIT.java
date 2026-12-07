package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ShiftJpaAdapterIT {

	@Autowired
	private ShiftJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID assignmentId;
	private UUID otherAssignmentId;

	@BeforeEach
	void cleanAndCreateAssignments() {
		jdbc.execute("truncate table stores, employees cascade");
		var storeId = UUID.randomUUID();
		var employeeId = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, 'Shift IT', 'test', 'test')",
				storeId);
		jdbc.update("""
				insert into employees (id, name, email, default_contracted_hours, created_by, updated_by)
				values (?, 'Ana', 'ana@example.com', 40, 'test', 'test')""", employeeId);
		assignmentId = insertAssignment(storeId, employeeId, 43);
		otherAssignmentId = insertAssignment(storeId, employeeId, 44);
	}

	private UUID insertAssignment(UUID storeId, UUID employeeId, int week) {
		var id = UUID.randomUUID();
		jdbc.update("""
				insert into weekly_assignments (id, store_id, employee_id, iso_year, week_number, contracted_hours,
				created_by, updated_by) values (?, ?, ?, 2026, ?, 10, 'test', 'test')""", id, storeId, employeeId,
				week);
		return id;
	}

	private Shift shift(UUID assignment, DayOfWeek day, int startHour, int endHour) {
		return new Shift(null, assignment, day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0), null);
	}

	@Test
	void createsAndReadsAShift() {
		var created = adapter.save(shift(assignmentId, DayOfWeek.WEDNESDAY, 9, 13));

		assertThat(created.id().version()).isEqualTo(7);
		assertThat(created.day()).isEqualTo(DayOfWeek.WEDNESDAY);
		assertThat(created.audit().version()).isZero();
		assertThat(created.audit().createdBy()).isEqualTo("system");
		assertThat(adapter.findById(created.id())).contains(created);
	}

	@Test
	void updateIncrementsTheVersionKeepsTheAssignmentAndRejectsStaleVersions() {
		var created = adapter.save(shift(assignmentId, DayOfWeek.MONDAY, 9, 13));

		var updated = adapter.save(new Shift(created.id(), assignmentId, DayOfWeek.FRIDAY, LocalTime.of(10, 15),
				LocalTime.of(14, 30), created.audit()));

		assertThat(updated.audit().version()).isEqualTo(1);
		assertThat(updated.startTime()).isEqualTo(LocalTime.of(10, 15));
		assertThat(updated.assignmentId()).isEqualTo(assignmentId);
		assertThatThrownBy(() -> adapter.save(new Shift(created.id(), assignmentId, DayOfWeek.MONDAY,
				LocalTime.of(9, 0), LocalTime.of(10, 0), created.audit())))
				.isInstanceOf(OptimisticLockingFailureException.class);
	}

	@Test
	void listsByAssignmentOrderedByDayAndStartTime() {
		var tuesdayLate = adapter.save(shift(assignmentId, DayOfWeek.TUESDAY, 15, 19));
		var tuesdayEarly = adapter.save(shift(assignmentId, DayOfWeek.TUESDAY, 9, 13));
		var monday = adapter.save(shift(assignmentId, DayOfWeek.MONDAY, 12, 20));
		adapter.save(shift(otherAssignmentId, DayOfWeek.MONDAY, 9, 13));

		assertThat(adapter.findByAssignmentId(assignmentId)).containsExactly(monday, tuesdayEarly, tuesdayLate);
	}

	@Test
	void findByAssignmentIdsOrdersByAssignmentDayStartAndIdAndHandlesEmptyInput() {
		var mondayLate = adapter.save(shift(assignmentId, DayOfWeek.MONDAY, 15, 19));
		var tuesday = adapter.save(shift(assignmentId, DayOfWeek.TUESDAY, 9, 13));
		var mondayEarly = adapter.save(shift(assignmentId, DayOfWeek.MONDAY, 9, 13));
		var other = adapter.save(shift(otherAssignmentId, DayOfWeek.MONDAY, 9, 13));
		var first = assignmentId.toString().compareTo(otherAssignmentId.toString()) < 0;
		var mine = List.of(mondayEarly, mondayLate, tuesday);

		assertThat(adapter.findByAssignmentIds(List.of(otherAssignmentId))).containsExactly(other);
		assertThat(adapter.findByAssignmentIds(List.of(assignmentId))).containsExactlyElementsOf(mine);
		var both = adapter.findByAssignmentIds(List.of(assignmentId, otherAssignmentId));
		assertThat(both).hasSize(4);
		assertThat(both.subList(first ? 0 : 1, first ? 3 : 4)).containsExactlyElementsOf(mine);
		assertThat(adapter.findByAssignmentIds(List.of())).isEmpty();
		assertThat(adapter.findByAssignmentIds(List.of(UUID.randomUUID()))).isEmpty();
	}

	@Test
	void findByEmployeeAndWeekCrossesStoresAndOrdersByDayStartAndId() {
		var employeeId = jdbc.queryForObject("select employee_id from weekly_assignments where id = ?", UUID.class,
				assignmentId);
		var otherStore = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, 'Other', 'test', 'test')",
				otherStore);
		var otherStoreAssignment = insertAssignment(otherStore, employeeId, 43);
		var otherEmployee = UUID.randomUUID();
		jdbc.update("""
				insert into employees (id, name, email, default_contracted_hours, created_by, updated_by)
				values (?, 'Bea', 'bea@example.com', 40, 'test', 'test')""", otherEmployee);
		var strangerAssignment = insertAssignment(otherStore, otherEmployee, 43);
		var tuesday = adapter.save(shift(assignmentId, DayOfWeek.TUESDAY, 9, 13));
		var mondayLate = adapter.save(shift(otherStoreAssignment, DayOfWeek.MONDAY, 15, 19));
		var mondayEarly = adapter.save(shift(assignmentId, DayOfWeek.MONDAY, 9, 13));
		adapter.save(shift(otherAssignmentId, DayOfWeek.MONDAY, 9, 13));
		adapter.save(shift(strangerAssignment, DayOfWeek.MONDAY, 9, 13));

		assertThat(adapter.findByEmployeeAndWeek(employeeId, new IsoWeek(2026, 43)))
				.containsExactly(mondayEarly, mondayLate, tuesday);
		assertThat(adapter.findByEmployeeAndWeek(employeeId, new IsoWeek(2026, 45))).isEmpty();
	}

	@Test
	void missingAssignmentIsTranslatedToNotFound() {
		assertThatThrownBy(() -> adapter.save(shift(UUID.randomUUID(), DayOfWeek.MONDAY, 9, 13)))
				.isInstanceOf(AssignmentNotFoundException.class);
	}

	@Test
	void deleteRemovesTheShiftAndRejectsStaleVersions() {
		var created = adapter.save(shift(assignmentId, DayOfWeek.MONDAY, 9, 13));
		var updated = adapter.save(new Shift(created.id(), assignmentId, DayOfWeek.MONDAY, LocalTime.of(9, 0),
				LocalTime.of(12, 0), created.audit()));

		assertThatThrownBy(() -> adapter.delete(created)).isInstanceOf(OptimisticLockingFailureException.class);
		adapter.delete(updated);

		assertThat(adapter.findById(created.id())).isEmpty();
	}

	@Test
	void databaseChecksRejectInvalidRows() {
		String insert = "insert into shifts (id, assignment_id, day_of_week, start_time, end_time, created_by, "
				+ "updated_by) values (gen_random_uuid(), ?, ?, ?::time, ?::time, 'test', 'test')";

		assertThatThrownBy(() -> jdbc.update(insert, assignmentId, 0, "09:00", "13:00"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insert, assignmentId, 8, "09:00", "13:00"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insert, assignmentId, 1, "13:00", "13:00"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insert, assignmentId, 1, "14:00", "13:00"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insert, assignmentId, 1, "09:07", "13:00"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insert, assignmentId, 1, "09:00", "13:00:30"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThat(jdbc.update(insert, assignmentId, 1, "09:00", "23:45")).isEqualTo(1);
	}

}
