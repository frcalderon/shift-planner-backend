package com.frcalderon.shiftplanner.balance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.employee.application.usecase.DeleteEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeHasBalanceMovementsException;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.repository.EmployeeRepository;
import com.frcalderon.shiftplanner.store.application.usecase.DeleteStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.StoreHasBalanceMovementsException;
import com.frcalderon.shiftplanner.store.domain.repository.StoreRepository;

@IntegrationTest
class ApplyBalanceMovementIT {

	@Autowired
	private ApplyBalanceMovementUseCase apply;

	@Autowired
	private EmployeeRepository employees;

	@Autowired
	private StoreRepository stores;

	@Autowired
	private DeleteEmployeeUseCase deleteEmployee;

	@Autowired
	private DeleteStoreUseCase deleteStore;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void clean() {
		jdbc.execute("truncate table employees, stores cascade");
	}

	private Employee newEmployee() {
		return employees.save(new Employee(null, "Ana", "ana@example.com", BigDecimal.TEN, null, null));
	}

	private static BalanceMovement adjustment(UUID employeeId, String hours) {
		return new BalanceMovement(null, employeeId, new BigDecimal(hours), BalanceMovementType.MANUAL_ADJUSTMENT,
				"Correction", null, null, null, null, null);
	}

	private BigDecimal storedBalance(UUID employeeId) {
		return jdbc.queryForObject("select current_balance from employees where id = ?", BigDecimal.class, employeeId);
	}

	@Test
	void aNewEmployeeStartsAtZero() {
		Employee employee = newEmployee();

		assertThat(employee.currentBalance()).isEqualTo(new BigDecimal("0.00"));
		assertThat(storedBalance(employee.id())).isEqualTo(new BigDecimal("0.00"));
	}

	@Test
	void applyingMixedMovementsLeavesTheBalanceEqualToTheirSum() {
		Employee employee = newEmployee();

		var first = apply.apply(adjustment(employee.id(), "2.5"));
		var second = apply.apply(adjustment(employee.id(), "-4.25"));
		var third = apply.apply(adjustment(employee.id(), "10"));

		assertThat(first.currentBalance()).isEqualTo(new BigDecimal("2.50"));
		assertThat(second.currentBalance()).isEqualTo(new BigDecimal("-1.75"));
		assertThat(third.currentBalance()).isEqualTo(new BigDecimal("8.25"));
		assertThat(first.movement().id()).isNotNull();
		assertThat(first.movement().createdBy()).isEqualTo("system");
		assertThat(first.movement().createdAt()).isNotNull();
		assertThat(storedBalance(employee.id())).isEqualTo(new BigDecimal("8.25"));
		assertThat(jdbc.queryForObject("select sum(hours_amount) from balance_movements where employee_id = ?",
				BigDecimal.class, employee.id())).isEqualTo(new BigDecimal("8.25"));
		assertThat(employees.findById(employee.id()).orElseThrow().currentBalance()).isEqualTo(new BigDecimal("8.25"));
	}

	@Test
	void concurrentMovementsAddUpExactlyAndKeepTheVersion() throws Exception {
		Employee employee = newEmployee();
		int threads = 50;
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
			List<Future<?>> futures = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				String hours = i % 5 == 0 ? "-0.25" : "0.25";
				futures.add(executor.submit(() -> {
					start.await();
					return apply.apply(adjustment(employee.id(), hours));
				}));
			}
			start.countDown();
			for (Future<?> future : futures) {
				future.get();
			}
		}

		// 40 x +0.25 and 10 x -0.25
		assertThat(storedBalance(employee.id())).isEqualTo(new BigDecimal("7.50"));
		assertThat(jdbc.queryForObject("select count(*) from balance_movements where employee_id = ?",
				Integer.class, employee.id())).isEqualTo(threads);
		assertThat(employees.findById(employee.id()).orElseThrow().audit().version()).isZero();
	}

	@Test
	void aMovementDoesNotInvalidateTheClientVersionNorTheUpdatedAt() {
		Employee employee = newEmployee();

		apply.apply(adjustment(employee.id(), "3"));

		Employee reloaded = employees.findById(employee.id()).orElseThrow();
		assertThat(reloaded.audit().version()).isEqualTo(employee.audit().version());
		assertThat(reloaded.audit().updatedAt()).isEqualTo(employee.audit().updatedAt());
		Employee updated = employees.save(new Employee(employee.id(), "Ana B", "ana@example.com", BigDecimal.TEN,
				null, employee.audit()));
		assertThat(updated.audit().version()).isEqualTo(1);
	}

	@Test
	void anUpdateWithAStaleBalanceNeverOverwritesIt() {
		Employee stale = newEmployee();
		apply.apply(adjustment(stale.id(), "5"));

		Employee withStaleBalance = new Employee(stale.id(), "Ana B", "ana@example.com", BigDecimal.TEN,
				stale.currentBalance(), stale.audit());
		employees.save(withStaleBalance);

		assertThat(storedBalance(stale.id())).isEqualTo(new BigDecimal("5.00"));
		Employee reloaded = employees.findById(stale.id()).orElseThrow();
		assertThat(reloaded.name()).isEqualTo("Ana B");
		assertThat(reloaded.currentBalance()).isEqualTo(new BigDecimal("5.00"));
	}

	@Test
	void unknownEmployeeIsRejectedAndLeavesNoMovement() {
		assertThatThrownBy(() -> apply.apply(adjustment(UUID.randomUUID(), "1")))
				.isInstanceOf(EmployeeNotFoundException.class);

		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isZero();
	}

	@Test
	void deletingAnEmployeeWithMovementsIsRejectedAndKeepsEverything() {
		Employee employee = newEmployee();
		apply.apply(adjustment(employee.id(), "1"));

		assertThatThrownBy(() -> deleteEmployee.delete(employee.id(), employee.audit().version()))
				.isInstanceOfSatisfying(EmployeeHasBalanceMovementsException.class, ex -> {
					assertThat(ex.code()).isEqualTo("EMPLOYEE_HAS_BALANCE_MOVEMENTS");
					assertThat(ex.properties()).containsEntry("employeeId", employee.id().toString());
				});

		assertThat(employees.findById(employee.id())).isPresent();
		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isEqualTo(1);
	}

	@Test
	void anEmployeeWithoutMovementsCanBeDeleted() {
		Employee employee = newEmployee();

		deleteEmployee.delete(employee.id(), employee.audit().version());

		assertThat(employees.findById(employee.id())).isEmpty();
	}

	@Test
	void deletingAStoreWithMovementsIsRejected() {
		Employee employee = newEmployee();
		Store store = stores.save(new Store(null, "Centro", "Calle 1", null));
		apply.apply(new BalanceMovement(null, employee.id(), new BigDecimal("1.5"), BalanceMovementType.WEEK_CLOSURE,
				"Week closure", 2026, 43, store.id(), null, null));

		assertThatThrownBy(() -> deleteStore.delete(store.id(), store.audit().version()))
				.isInstanceOfSatisfying(StoreHasBalanceMovementsException.class, ex -> {
					assertThat(ex.code()).isEqualTo("STORE_HAS_BALANCE_MOVEMENTS");
					assertThat(ex.properties()).containsEntry("storeId", store.id().toString());
				});

		assertThat(stores.findById(store.id())).isPresent();
	}

	@Test
	void movementsAreStoredWithWeekAndStoreForClosures() {
		Employee employee = newEmployee();
		Store store = stores.save(new Store(null, "Centro", "Calle 1", null));

		var result = apply.apply(new BalanceMovement(null, employee.id(), new BigDecimal("-1.5"),
				BalanceMovementType.WEEK_CLOSURE, "Week closure", 2026, 43, store.id(), null, null));

		assertThat(result.movement().year()).isEqualTo(2026);
		assertThat(result.movement().weekNumber()).isEqualTo(43);
		assertThat(result.movement().storeId()).isEqualTo(store.id());
		assertThat(result.movement().type()).isEqualTo(BalanceMovementType.WEEK_CLOSURE);
	}

	@Test
	void aFailureAfterTheInsertRollsBackTheMovement() {
		Employee employee = newEmployee();
		jdbc.update("update employees set current_balance = 9999999.00 where id = ?", employee.id());

		assertThatThrownBy(() -> apply.apply(adjustment(employee.id(), "9999.99")))
				.isInstanceOf(DataAccessException.class);

		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isZero();
		assertThat(storedBalance(employee.id())).isEqualTo(new BigDecimal("9999999.00"));
	}

	@Test
	void aMovementWithAnIdIsRejected() {
		Employee employee = newEmployee();
		BalanceMovement withId = new BalanceMovement(UUID.randomUUID(), employee.id(), BigDecimal.ONE,
				BalanceMovementType.MANUAL_ADJUSTMENT, "Correction", null, null, null, null, null);

		assertThatThrownBy(() -> apply.apply(withId)).isInstanceOf(IllegalArgumentException.class);

		assertThat(jdbc.queryForObject("select count(*) from balance_movements", Integer.class)).isZero();
		assertThat(storedBalance(employee.id())).isEqualTo(new BigDecimal("0.00"));
	}

}
