package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

@IntegrationTest
class BalanceMovementJpaAdapterIT {

	@Autowired
	private BalanceMovementJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID employee;

	@BeforeEach
	void setUp() {
		jdbc.execute("truncate table employees, stores cascade");
		employee = insertEmployee("ana@example.com");
	}

	private UUID insertEmployee(String email) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into employees (id, name, email, default_contracted_hours, created_by, updated_by) "
				+ "values (?, 'Ana', ?, 10, 'system', 'system')", id, email);
		return id;
	}

	private UUID insertMovement(UUID employeeId, String type, String createdAt) {
		UUID id = UUID.randomUUID();
		insertMovement(id, employeeId, type, createdAt);
		return id;
	}

	private void insertMovement(UUID id, UUID employeeId, String type, String createdAt) {
		if (type.equals("WEEK_CLOSURE")) {
			UUID store = UUID.randomUUID();
			jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, 'S', 'system', 'system')", store);
			jdbc.update("insert into balance_movements (id, employee_id, hours_amount, type, reason, year, week_number, "
					+ "store_id, created_at, created_by) values (?, ?, 1, 'WEEK_CLOSURE', 'r', 2026, 10, ?, ?::timestamptz, 'system')",
					id, employeeId, store, createdAt);
		}
		else {
			jdbc.update("insert into balance_movements (id, employee_id, hours_amount, type, reason, created_at, created_by) "
					+ "values (?, ?, 1, 'MANUAL_ADJUSTMENT', 'r', ?::timestamptz, 'system')", id, employeeId, createdAt);
		}
	}

	private static List<UUID> ids(PageResult<BalanceMovement> page) {
		return page.content().stream().map(BalanceMovement::id).toList();
	}

	private PageResult<BalanceMovement> find(BalanceMovementType type, String from, String to, int page, int size) {
		return adapter.findByEmployee(employee, type, from == null ? null : Instant.parse(from),
				to == null ? null : Instant.parse(to), page, size);
	}

	@Test
	void savingAMovementOfAnEmployeeDeletedMeanwhileIsReportedAsNotFound() {
		UUID gone = UUID.randomUUID();
		BalanceMovement movement = new BalanceMovement(null, gone, BigDecimal.ONE, BalanceMovementType.MANUAL_ADJUSTMENT,
				"Correction", null, null, null, null, null);

		assertThatThrownBy(() -> adapter.save(movement)).isInstanceOfSatisfying(EmployeeNotFoundException.class,
				ex -> assertThat(ex.getMessage()).contains(gone.toString()));
	}

	@Test
	void ordersNewestFirstAndBreaksTiesByIdDescending() {
		UUID oldest = insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-01T10:00:00Z");
		UUID newest = insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-03T10:00:00Z");
		UUID tieLow = UUID.fromString("00000000-0000-7000-8000-000000000001");
		UUID tieHigh = UUID.fromString("00000000-0000-7000-8000-000000000002");
		insertMovement(tieLow, employee, "MANUAL_ADJUSTMENT", "2026-10-02T10:00:00Z");
		insertMovement(tieHigh, employee, "MANUAL_ADJUSTMENT", "2026-10-02T10:00:00Z");

		assertThat(ids(find(null, null, null, 0, 20))).containsExactly(newest, tieHigh, tieLow, oldest);
	}

	@Test
	void onlyListsMovementsOfTheRequestedEmployee() {
		UUID other = insertEmployee("bea@example.com");
		UUID mine = insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-01T10:00:00Z");
		insertMovement(other, "MANUAL_ADJUSTMENT", "2026-10-02T10:00:00Z");

		assertThat(ids(find(null, null, null, 0, 20))).containsExactly(mine);
	}

	@Test
	void paginatesWithTotals() {
		for (int day = 1; day <= 5; day++) {
			insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-0" + day + "T10:00:00Z");
		}

		PageResult<BalanceMovement> second = find(null, null, null, 1, 2);

		assertThat(second.content()).hasSize(2);
		assertThat(second.page()).isEqualTo(1);
		assertThat(second.size()).isEqualTo(2);
		assertThat(second.totalElements()).isEqualTo(5);
		assertThat(second.totalPages()).isEqualTo(3);
		assertThat(second.content().get(0).createdAt()).isEqualTo(Instant.parse("2026-10-03T10:00:00Z"));
		assertThat(find(null, null, null, 2, 2).content()).hasSize(1);
		assertThat(find(null, null, null, 3, 2).content()).isEmpty();
	}

	@Test
	void filtersByType() {
		insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-01T10:00:00Z");
		UUID closure = insertMovement(employee, "WEEK_CLOSURE", "2026-10-02T10:00:00Z");

		assertThat(ids(find(BalanceMovementType.WEEK_CLOSURE, null, null, 0, 20))).containsExactly(closure);
		assertThat(find(BalanceMovementType.MANUAL_ADJUSTMENT, null, null, 0, 20).totalElements()).isEqualTo(1);
	}

	@Test
	void fromIsInclusiveAndToIsExclusive() {
		insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-01T09:59:59Z");
		UUID atFrom = insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-01T10:00:00Z");
		UUID inside = insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-01T15:00:00Z");
		insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-10-02T10:00:00Z");

		assertThat(ids(find(null, "2026-10-01T10:00:00Z", "2026-10-02T10:00:00Z", 0, 20)))
				.containsExactly(inside, atFrom);
		assertThat(find(null, "2026-10-02T10:00:01Z", null, 0, 20).totalElements()).isZero();
	}

	@Test
	void springForwardDayBoundariesInMadridAreRespected() {
		// 2026-03-29 in Europe/Madrid runs from 2026-03-28T23:00Z to 2026-03-29T22:00Z
		insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-03-28T22:59:59Z");
		UUID first = insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-03-28T23:00:00Z");
		UUID last = insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-03-29T21:59:59Z");
		insertMovement(employee, "MANUAL_ADJUSTMENT", "2026-03-29T22:00:00Z");

		assertThat(ids(find(null, "2026-03-28T23:00:00Z", "2026-03-29T22:00:00Z", 0, 20)))
				.containsExactly(last, first);
	}

}
