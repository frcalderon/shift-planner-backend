package com.frcalderon.shiftplanner.employee.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static com.frcalderon.shiftplanner.TestJwts.manager;
import static com.frcalderon.shiftplanner.TestJwts.withoutKnownRoles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.frcalderon.shiftplanner.shared.infrastructure.config.SecurityConfig;
import com.frcalderon.shiftplanner.employee.application.usecase.CreateEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.application.usecase.DeleteEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.application.usecase.GetEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesUseCase;
import com.frcalderon.shiftplanner.employee.application.usecase.UpdateEmployeeUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeEmailTakenException;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;
import com.frcalderon.shiftplanner.employee.domain.exception.InvalidEmployeeException;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.PageResult;

@WebMvcTest(EmployeeController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, EmployeeRestMapperImpl.class })
class EmployeeControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";

	private static final Audit AUDIT = new Audit(Instant.parse("2026-10-19T10:00:00Z"), "system",
			Instant.parse("2026-10-19T11:30:00Z"), "system", 0L);

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private CreateEmployeeUseCase createEmployee;

	@MockitoBean
	private GetEmployeeUseCase getEmployee;

	@MockitoBean
	private ListEmployeesUseCase listEmployees;

	@MockitoBean
	private UpdateEmployeeUseCase updateEmployee;

	@MockitoBean
	private DeleteEmployeeUseCase deleteEmployee;

	private final UUID id = UUID.randomUUID();

	private static Audit audit(long version) {
		return new Audit(AUDIT.createdAt(), AUDIT.createdBy(), AUDIT.updatedAt(), AUDIT.updatedBy(), version);
	}

	private Employee employee(long version) {
		return new Employee(id, "Ana", "ana@example.com", new BigDecimal("37.5"), null, audit(version));
	}

	private static String body(String name, String email, String hours) {
		return "{\"name\":" + name + ",\"email\":" + email + ",\"defaultContractedHours\":" + hours + "}";
	}

	private static final String VALID = body("\"Ana\"", "\"ana@example.com\"", "37.5");

	@Test
	void createReturns201WithTwoDecimalHours() {
		given(createEmployee.create(any(), any(), any())).willReturn(employee(0));

		var result = post(VALID);

		assertThat(result).hasStatus(201).doesNotContainHeader("Location").doesNotContainHeader("ETag")
				.bodyText().contains("\"defaultContractedHours\":37.50");
		assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("ana@example.com");
		assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(0);
		verify(createEmployee).create("Ana", "ana@example.com", new BigDecimal("37.5"));
	}

	@Test
	void getReturnsAuditFieldsAndVersion() {
		given(getEmployee.get(id)).willReturn(employee(5));

		var result = mvc.get().with(admin()).uri("/api/v1/employees/{id}", id).exchange();

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.createdAt").isEqualTo("2026-10-19T10:00:00Z");
		assertThat(result).bodyJson().extractingPath("$.updatedBy").isEqualTo("system");
		assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(id.toString());
	}

	@Test
	void getRendersCurrentBalanceWithTwoDecimals() {
		given(getEmployee.get(id)).willReturn(new Employee(id, "Ana", "ana@example.com", new BigDecimal("37.5"),
				new BigDecimal("-2.5"), audit(1)));

		var result = mvc.get().with(admin()).uri("/api/v1/employees/{id}", id).exchange();

		assertThat(result).hasStatus(200).bodyText().contains("\"currentBalance\":-2.50");
	}

	@Test
	void updatePassesTheIfMatchVersionAndReturnsTheNewOne() {
		given(updateEmployee.update(any(), anyLong(), any(), any(), any())).willReturn(employee(4));

		var result = put("3", VALID);

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.version").isEqualTo(4);
		verify(updateEmployee).update(id, 3, "Ana", "ana@example.com", new BigDecimal("37.5"));
	}

	@Test
	void deleteReturns204() {
		assertThat(delete("2")).hasStatus(204);
		verify(deleteEmployee).delete(id, 2);
	}

	@Test
	void listReturnsPageWithMetadata() {
		given(listEmployees.list(1, 2)).willReturn(new PageResult<>(List.of(employee(0)), 1, 2, 3));

		var result = mvc.get().with(admin()).uri("/api/v1/employees?page=1&size=2").exchange();

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.page.totalPages").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.page.totalElements").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.content[0].name").isEqualTo("Ana");
	}

	@Test
	void listRejectsSizeOverMaximum() {
		var result = mvc.get().with(admin()).uri("/api/v1/employees?size=101").exchange();

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON)
				.bodyJson().extractingPath("$.errors[0].field").isEqualTo("size");
	}

	@Test
	void missingFieldsReturn400WithAnErrorPerField() {
		var result = post("{}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asList()
				.containsExactlyInAnyOrder("name", "email", "defaultContractedHours");
		assertThat(result).bodyJson().extractingPath("$.errors[*].code").asList().containsOnly("NotNull");
		verifyNoInteractions(createEmployee);
	}

	@Test
	void tooLongNameAndEmailReturn400() {
		var result = post(body("\"" + "a".repeat(101) + "\"", "\"a@" + "b".repeat(60).concat(".").repeat(5) + "com\"", "1"));

		assertThat(result).hasStatus(400);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asList()
				.contains("name", "email");
		assertThat(result).bodyJson().extractingPath("$.errors[*].code").asList().contains("Size");
	}

	@Test
	void malformedEmailReturns400() {
		var result = post(body("\"Ana\"", "\"not-an-email\"", "1"));

		assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[0].field").isEqualTo("email");
		verifyNoInteractions(createEmployee);
	}

	@Test
	void hoursOutOfRangeReturn400() {
		for (String hours : new String[] { "-1", "168.01" }) {
			var result = post(body("\"Ana\"", "\"ana@example.com\"", hours));

			assertThat(result).as(hours).hasStatus(400).bodyJson().extractingPath("$.errors[0].field")
					.isEqualTo("defaultContractedHours");
		}
		verifyNoInteractions(createEmployee);
	}

	@Test
	void nonNumericHoursReturn400() {
		assertThat(post(body("\"Ana\"", "\"ana@example.com\"", "\"abc\""))).hasStatus(400).hasContentType(PROBLEM_JSON);
	}

	@Test
	void domainValidationErrorReturns400WithTheField() {
		given(createEmployee.create(any(), any(), any())).willThrow(new InvalidEmployeeException(
				"defaultContractedHours", "Scale", "defaultContractedHours must have at most 2 decimals"));

		var result = post(body("\"Ana\"", "\"ana@example.com\"", "1.234"));

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("defaultContractedHours");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Scale");
	}

	@Test
	void emailTakenOnCreateReturns409WithCodeAndEmail() {
		given(createEmployee.create(any(), any(), any())).willThrow(new EmployeeEmailTakenException("ana@example.com"));

		var result = post(VALID);

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("EMPLOYEE_EMAIL_TAKEN");
		assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("ana@example.com");
	}

	@Test
	void emailTakenOnUpdateReturns409() {
		given(updateEmployee.update(any(), anyLong(), any(), any(), any()))
				.willThrow(new EmployeeEmailTakenException("ana@example.com"));

		var result = put("0", VALID);

		assertThat(result).hasStatus(409).bodyJson().extractingPath("$.code").isEqualTo("EMPLOYEE_EMAIL_TAKEN");
	}

	@Test
	void unknownEmployeeReturns404() {
		given(getEmployee.get(id)).willThrow(new EmployeeNotFoundException(id));
		given(updateEmployee.update(any(), anyLong(), any(), any(), any())).willThrow(new EmployeeNotFoundException(id));
		doThrow(new EmployeeNotFoundException(id)).when(deleteEmployee).delete(any(), anyLong());

		var get = mvc.get().with(admin()).uri("/api/v1/employees/{id}", id).exchange();

		assertThat(get).hasStatus(404).hasContentType(PROBLEM_JSON).bodyJson().extractingPath("$.detail")
				.isEqualTo("Employee not found: " + id);
		assertThat(put("0", VALID)).hasStatus(404);
		assertThat(delete("0")).hasStatus(404);
	}

	@Test
	void optimisticLockingFailureReturns412() {
		given(updateEmployee.update(any(), anyLong(), any(), any(), any()))
				.willThrow(new OptimisticLockingFailureException("stale"));
		doThrow(new OptimisticLockingFailureException("stale")).when(deleteEmployee).delete(any(), anyLong());

		assertThat(put("1", VALID)).hasStatus(412).hasContentType(PROBLEM_JSON);
		assertThat(delete("1")).hasStatus(412).hasContentType(PROBLEM_JSON);
	}

	@Test
	void missingOrEmptyIfMatchReturns428() {
		assertThat(mvc.put().with(admin()).uri("/api/v1/employees/{id}", id).contentType(MediaType.APPLICATION_JSON).content(VALID)
				.exchange()).hasStatus(428).hasContentType(PROBLEM_JSON);
		assertThat(put("", VALID)).hasStatus(428);
		assertThat(mvc.delete().with(admin()).uri("/api/v1/employees/{id}", id).exchange()).hasStatus(428)
				.hasContentType(PROBLEM_JSON);
		verifyNoInteractions(updateEmployee, deleteEmployee);
	}

	@Test
	void updateWithInvalidBodyReportsBodyFieldsNotParameterName() {
		var result = put("1", "{}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asList().doesNotContain("request")
				.contains("name");
		verifyNoInteractions(updateEmployee);
	}

	@Test
	void negativeIfMatchReportsTheHeaderNameAsField() {
		var result = put("-1", VALID);

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("If-Match");
	}

	@Test
	void nonNumericIfMatchReturns400WithoutCallingTheUseCase() {
		for (String value : new String[] { "\"3\"", "*", "abc", "1.5", "-1" }) {
			assertThat(put(value, VALID)).as(value).hasStatus(400).hasContentType(PROBLEM_JSON);
			assertThat(delete(value)).as(value).hasStatus(400).hasContentType(PROBLEM_JSON);
		}
		verify(updateEmployee, never()).update(any(), anyLong(), any(), any(), any());
		verify(deleteEmployee, never()).delete(any(), anyLong());
	}

	@Test
	void nonUuidIdReturns400() {
		assertThat(mvc.get().with(admin()).uri("/api/v1/employees/not-a-uuid").exchange()).hasStatus(400).hasContentType(PROBLEM_JSON);
	}

	@Test
	void unexpectedFailureFallsThroughToTheGlobalHandlerAs500() {
		given(getEmployee.get(id)).willThrow(new IllegalStateException("secret internal detail"));

		var result = mvc.get().with(admin()).uri("/api/v1/employees/{id}", id).exchange();

		assertThat(result).hasStatus(500).hasContentType(PROBLEM_JSON).bodyJson().extractingPath("$.detail")
				.isEqualTo("An unexpected error occurred.");
		assertThat(result).bodyText().doesNotContain("secret internal detail");
	}

	private MvcTestResult post(String json) {
		return mvc.post().with(admin()).uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
	}

	private MvcTestResult put(String ifMatch, String json) {
		return mvc.put().with(admin()).uri("/api/v1/employees/{id}", id).header("If-Match", ifMatch)
				.contentType(MediaType.APPLICATION_JSON).content(json).exchange();
	}

	private MvcTestResult delete(String ifMatch) {
		return mvc.delete().with(admin()).uri("/api/v1/employees/{id}", id).header("If-Match", ifMatch).exchange();
	}

	@Test
	void requestWithoutTokenReturns401Problem() {
		var result = mvc.get().uri("/api/v1/employees").exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json")
				.hasHeader("WWW-Authenticate", "Bearer");
	}

	@Test
	void managerCannotCreateEmployee() {
		var result = mvc.post().with(manager()).uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).content(VALID).exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(createEmployee);
	}

	@Test
	void managerCannotUpdateEmployee() {
		var result = mvc.put().with(manager()).uri("/api/v1/employees/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70").header("If-Match", "0").contentType(MediaType.APPLICATION_JSON).content(VALID).exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(updateEmployee);
	}

	@Test
	void managerCannotDeleteEmployee() {
		var result = mvc.delete().with(manager()).uri("/api/v1/employees/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70").header("If-Match", "0").exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(deleteEmployee);
	}

	@Test
	void userWithoutKnownRolesCannotListEmployees() {
		var result = mvc.get().with(withoutKnownRoles()).uri("/api/v1/employees").exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(listEmployees);
	}

	@Test
	void managerCanListEmployees() {
		given(listEmployees.list(anyInt(), anyInt()))
				.willReturn(new PageResult<>(List.of(), 0, 20, 0));

		assertThat(mvc.get().with(manager()).uri("/api/v1/employees").exchange()).hasStatusOk();
	}

}
