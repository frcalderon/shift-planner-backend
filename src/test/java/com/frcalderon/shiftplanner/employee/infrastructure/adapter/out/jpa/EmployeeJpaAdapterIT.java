package com.frcalderon.shiftplanner.employee.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeEmailTakenException;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EmployeeJpaAdapterIT {

	@Autowired
	private EmployeeJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void cleanEmployees() {
		jdbc.execute("truncate table employees cascade");
	}

	@Test
	void createsAndReadsEmployeeWithTwoDecimalHours() {
		Employee created = adapter.save(newEmployee("Ana", "ana@example.com", "37.5"));

		assertThat(created.id().version()).isEqualTo(7);
		assertThat(created.defaultContractedHours()).isEqualTo(new BigDecimal("37.50"));
		assertThat(adapter.findById(created.id())).contains(created);
	}

	@Test
	void createFillsAuditFieldsAndVersion() {
		Employee created = adapter.save(newEmployee("Ana", "ana@example.com", "40"));

		assertThat(created.audit().version()).isZero();
		assertThat(created.audit().createdBy()).isEqualTo("system");
		assertThat(created.audit().updatedBy()).isEqualTo("system");
		assertThat(created.audit().createdAt()).isNotNull().isEqualTo(created.audit().updatedAt());
	}

	@Test
	void updateIncrementsTheVersionAndKeepsCreationAudit() {
		Employee created = adapter.save(newEmployee("Ana", "ana@example.com", "40"));

		Employee updated = adapter.save(new Employee(created.id(), "Ana B", "ana@example.com",
				new BigDecimal("20"), null, created.audit()));

		assertThat(updated.audit().version()).isEqualTo(1);
		assertThat(updated.audit().createdAt()).isEqualTo(created.audit().createdAt());
		assertThat(updated.defaultContractedHours()).isEqualTo(new BigDecimal("20.00"));
		assertThat(adapter.findById(created.id())).contains(updated);
	}

	@Test
	void saveWithAStaleVersionIsRejected() {
		Employee original = adapter.save(newEmployee("Ana", "ana@example.com", "40"));
		Employee current = adapter.save(new Employee(original.id(), "Ana B", "ana@example.com",
				BigDecimal.TEN, null, original.audit()));

		assertThatThrownBy(() -> adapter.save(new Employee(original.id(), "Ana C", "ana@example.com",
				BigDecimal.TEN, null, original.audit()))).isInstanceOf(OptimisticLockingFailureException.class);
		assertThat(adapter.findById(original.id())).contains(current);
	}

	@Test
	void deleteRemovesTheEmployeeAndRejectsAStaleVersion() {
		Employee original = adapter.save(newEmployee("Ana", "ana@example.com", "40"));
		Employee current = adapter.save(new Employee(original.id(), "Ana B", "ana@example.com",
				BigDecimal.TEN, null, original.audit()));

		assertThatThrownBy(() -> adapter.delete(original)).isInstanceOf(OptimisticLockingFailureException.class);
		adapter.delete(current);

		assertThat(adapter.findById(original.id())).isEmpty();
	}

	@Test
	void findsAllPagedOrderedByNameThenId() {
		adapter.save(newEmployee("Charlie", "c@example.com", "1"));
		adapter.save(newEmployee("Alpha", "a@example.com", "1"));
		adapter.save(newEmployee("Echo", "e@example.com", "1"));
		adapter.save(newEmployee("Bravo", "b@example.com", "1"));
		adapter.save(newEmployee("Delta", "d@example.com", "1"));

		PageResult<Employee> first = adapter.findAll(0, 2);
		PageResult<Employee> last = adapter.findAll(2, 2);

		assertThat(first.content()).extracting(Employee::name).containsExactly("Alpha", "Bravo");
		assertThat(first.totalElements()).isEqualTo(5);
		assertThat(first.totalPages()).isEqualTo(3);
		assertThat(last.content()).extracting(Employee::name).containsExactly("Echo");
	}

	@Test
	void findsAllBreaksNameTiesById() {
		for (int i = 0; i < 6; i++) {
			adapter.save(newEmployee("Same name", "same" + i + "@example.com", "1"));
		}

		List<String> ids = adapter.findAll(0, 10).content().stream()
				.map(employee -> employee.id().toString()).toList();

		assertThat(ids).hasSize(6).isSorted();
	}

	@Test
	void existsByEmailIgnoresCaseAndHonoursTheExclusion() {
		Employee ana = adapter.save(newEmployee("Ana", "Ana@Example.com", "40"));

		assertThat(adapter.existsByEmail("ana@example.com", null)).isTrue();
		assertThat(adapter.existsByEmail("ANA@EXAMPLE.COM", null)).isTrue();
		assertThat(adapter.existsByEmail("other@example.com", null)).isFalse();
		assertThat(adapter.existsByEmail("ana@example.com", ana.id())).isFalse();
		assertThat(adapter.existsByEmail("ana@example.com", java.util.UUID.randomUUID())).isTrue();
	}

	@Test
	void uniqueIndexOnLowerEmailIsReportedAsEmailTakenOnCreate() {
		adapter.save(newEmployee("Ana", "A@x.com", "40"));

		assertThatThrownBy(() -> adapter.save(newEmployee("Other", "a@x.com", "40")))
				.isInstanceOfSatisfying(EmployeeEmailTakenException.class,
						ex -> assertThat(ex.properties()).containsEntry("email", "a@x.com"));
	}

	@Test
	void uniqueIndexOnLowerEmailIsReportedAsEmailTakenOnUpdate() {
		adapter.save(newEmployee("Ana", "ana@x.com", "40"));
		Employee bea = adapter.save(newEmployee("Bea", "bea@x.com", "40"));

		assertThatThrownBy(() -> adapter.save(new Employee(bea.id(), "Bea", "ANA@x.com", BigDecimal.TEN, null, bea.audit())))
				.isInstanceOf(EmployeeEmailTakenException.class);
		assertThat(adapter.findById(bea.id())).contains(bea);
	}

	@Test
	void otherIntegrityViolationsAreNotTranslated() {
		jdbc.update("insert into employees (id, name, email, default_contracted_hours, created_by, updated_by) "
				+ "values (gen_random_uuid(), 'Ana', 'ana@x.com', 10, 'system', 'system')");

		assertThatThrownBy(() -> jdbc.update("insert into employees (id, name, email, default_contracted_hours, "
				+ "created_by, updated_by) values (gen_random_uuid(), 'Bea', 'bea@x.com', 169, 'system', 'system')"))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void databaseRejectsHoursOutsideTheRangeAndBlankNames() {
		for (String hours : new String[] { "-0.01", "168.01" }) {
			assertThatThrownBy(() -> insert("Ana", "ana@x.com", hours))
					.isInstanceOf(DataIntegrityViolationException.class);
		}
		assertThatThrownBy(() -> insert("  ", "ana@x.com", "10")).isInstanceOf(DataIntegrityViolationException.class);
		insert("Ana", "ana@x.com", "168");
		insert("Bea", "bea@x.com", "0");
		assertThat(jdbc.queryForObject("select count(*) from employees", Integer.class)).isEqualTo(2);
	}

	private void insert(String name, String email, String hours) {
		jdbc.update("insert into employees (id, name, email, default_contracted_hours, created_by, updated_by) "
				+ "values (gen_random_uuid(), ?, ?, ?, 'system', 'system')", name, email, new BigDecimal(hours));
	}

	private static Employee newEmployee(String name, String email, String hours) {
		return new Employee(null, name, email, new BigDecimal(hours), null, null);
	}

}
