package com.frcalderon.shiftplanner.planning.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.EmployeeAlreadyAssignedException;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WeeklyAssignmentJpaAdapterIT {

	@Autowired
	private WeeklyAssignmentJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID storeId;
	private UUID employeeId;
	private final IsoWeek week = new IsoWeek(2026, 43);

	@BeforeEach
	void cleanAndCreateParents() {
		jdbc.execute("truncate table stores, employees cascade");
		storeId = UUID.randomUUID();
		employeeId = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, 'Assignment IT', 'test', 'test')",
				storeId);
		insertEmployee(employeeId, "ana@example.com");
	}

	private void insertEmployee(UUID id, String email) {
		jdbc.update("""
				insert into employees (id, name, email, default_contracted_hours, created_by, updated_by)
				values (?, 'Ana', ?, 40, 'test', 'test')""", id, email);
	}

	private WeeklyAssignment assignment(UUID employee, IsoWeek w, String hours) {
		return new WeeklyAssignment(null, storeId, employee, w, new BigDecimal(hours), null);
	}

	@Test
	void createsAndReadsAnAssignment() {
		var created = adapter.save(assignment(employeeId, week, "37.5"));

		assertThat(created.id().version()).isEqualTo(7);
		assertThat(created.week()).isEqualTo(week);
		assertThat(created.contractedHours()).isEqualTo(new BigDecimal("37.50"));
		assertThat(created.audit().version()).isZero();
		assertThat(created.audit().createdBy()).isEqualTo("system");
		assertThat(adapter.findById(created.id())).contains(created);
	}

	@Test
	void updateIncrementsTheVersionAndStaleVersionIsRejected() {
		var created = adapter.save(assignment(employeeId, week, "40"));

		var updated = adapter.save(new WeeklyAssignment(created.id(), storeId, employeeId, week,
				new BigDecimal("20"), created.audit()));

		assertThat(updated.audit().version()).isEqualTo(1);
		assertThat(updated.contractedHours()).isEqualTo(new BigDecimal("20.00"));
		assertThatThrownBy(() -> adapter.save(new WeeklyAssignment(created.id(), storeId, employeeId, week,
				new BigDecimal("10"), created.audit()))).isInstanceOf(OptimisticLockingFailureException.class);
	}

	@Test
	void listsByStoreAndWeekOnly() {
		var otherEmployee = UUID.randomUUID();
		insertEmployee(otherEmployee, "bea@example.com");
		var mine = adapter.save(assignment(employeeId, week, "10"));
		var sameWeekOther = adapter.save(assignment(otherEmployee, week, "10"));
		adapter.save(assignment(employeeId, new IsoWeek(2026, 44), "10"));

		assertThat(adapter.findByStoreAndWeek(storeId, week)).containsExactlyInAnyOrder(mine, sameWeekOther);
		assertThat(adapter.findByStoreAndWeek(UUID.randomUUID(), week)).isEmpty();
	}

	@Test
	void existsByStoreEmployeeAndWeek() {
		adapter.save(assignment(employeeId, week, "10"));

		assertThat(adapter.existsByStoreAndEmployeeAndWeek(storeId, employeeId, week)).isTrue();
		assertThat(adapter.existsByStoreAndEmployeeAndWeek(storeId, employeeId, new IsoWeek(2026, 44))).isFalse();
		assertThat(adapter.existsByStoreAndEmployeeAndWeek(storeId, UUID.randomUUID(), week)).isFalse();
	}

	@Test
	void duplicateIsTranslated() {
		adapter.save(assignment(employeeId, week, "10"));

		assertThatThrownBy(() -> adapter.save(assignment(employeeId, week, "20")))
				.isInstanceOfSatisfying(EmployeeAlreadyAssignedException.class,
						ex -> assertThat(ex.properties()).containsEntry("employeeId", employeeId));
	}

	@Test
	void missingParentsAreTranslatedToNotFound() {
		assertThatThrownBy(() -> adapter.save(new WeeklyAssignment(null, UUID.randomUUID(), employeeId, week,
				BigDecimal.TEN, null))).isInstanceOf(StoreNotFoundException.class);
		assertThatThrownBy(() -> adapter.save(assignment(UUID.randomUUID(), week, "10")))
				.isInstanceOf(EmployeeNotFoundException.class);
	}

	@Test
	void deleteRemovesTheAssignmentAndStaleVersionIsRejected() {
		var created = adapter.save(assignment(employeeId, week, "10"));
		var updated = adapter.save(new WeeklyAssignment(created.id(), storeId, employeeId, week, BigDecimal.ONE,
				created.audit()));

		assertThatThrownBy(() -> adapter.delete(created)).isInstanceOf(OptimisticLockingFailureException.class);
		adapter.delete(updated);

		assertThat(adapter.findById(created.id())).isEmpty();
	}

	@Test
	void databaseChecksRejectInvalidRows() {
		var id = UUID.randomUUID();
		String insert = "insert into weekly_assignments (id, store_id, employee_id, iso_year, week_number, "
				+ "contracted_hours, created_by, updated_by) values (?, ?, ?, ?, ?, ?, 'test', 'test')";

		assertThatThrownBy(() -> jdbc.update(insert, id, storeId, employeeId, 2026, 54, 10))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insert, id, storeId, employeeId, 2026, 0, 10))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insert, id, storeId, employeeId, 2026, 43, -1))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insert, id, storeId, employeeId, 2026, 43, 168.01))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThat(jdbc.update(insert, id, storeId, employeeId, 2026, 43, 168)).isEqualTo(1);
	}

}
