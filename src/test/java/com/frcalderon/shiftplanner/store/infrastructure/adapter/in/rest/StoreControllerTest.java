package com.frcalderon.shiftplanner.store.infrastructure.adapter.in.rest;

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

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.frcalderon.shiftplanner.shared.infrastructure.config.SecurityConfig;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.PageResult;
import com.frcalderon.shiftplanner.shared.domain.exception.BusinessRuleViolationException;
import com.frcalderon.shiftplanner.store.application.usecase.CreateStoreUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.DeleteStoreUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.ListStoresUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.UpdateStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.store.domain.exception.InvalidStoreException;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;

@WebMvcTest(StoreController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, StoreRestMapperImpl.class })
class StoreControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";

	private static final Audit AUDIT = new Audit(Instant.parse("2026-10-19T10:00:00Z"), "system",
			Instant.parse("2026-10-19T11:30:00Z"), "system", 0L);

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private CreateStoreUseCase createStore;

	@MockitoBean
	private GetStoreUseCase getStore;

	@MockitoBean
	private ListStoresUseCase listStores;

	@MockitoBean
	private UpdateStoreUseCase updateStore;

	@MockitoBean
	private DeleteStoreUseCase deleteStore;

	private final UUID id = UUID.randomUUID();

	private static Audit audit(long version) {
		return new Audit(AUDIT.createdAt(), AUDIT.createdBy(), AUDIT.updatedAt(), AUDIT.updatedBy(), version);
	}

	@Test
	void createReturns201WithoutLocationNorEtag() {
		given(createStore.create(any(), any())).willReturn(new Store(id, "Centro", "Calle 1", audit(0)));

		var result = mvc.post().with(admin()).uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Centro\",\"address\":\"Calle 1\"}").exchange();

		assertThat(result).hasStatus(201).doesNotContainHeader("Location").doesNotContainHeader("ETag")
				.bodyJson().extractingPath("$.name").isEqualTo("Centro");
		assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(0);
		verify(createStore).create("Centro", "Calle 1");
	}

	@Test
	void responseIncludesAuditFieldsAndVersion() {
		given(getStore.get(id)).willReturn(new Store(id, "Centro", null, audit(5)));

		var result = mvc.get().with(admin()).uri("/api/v1/stores/{id}", id).exchange();

		assertThat(result).hasStatus(200).doesNotContainHeader("ETag")
				.bodyJson().extractingPath("$.createdAt").isEqualTo("2026-10-19T10:00:00Z");
		assertThat(result).bodyJson().extractingPath("$.createdBy").isEqualTo("system");
		assertThat(result).bodyJson().extractingPath("$.updatedAt").isEqualTo("2026-10-19T11:30:00Z");
		assertThat(result).bodyJson().extractingPath("$.updatedBy").isEqualTo("system");
		assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(id.toString());
	}

	@Test
	void updatePassesTheIfMatchVersionAndReturnsTheNewOne() {
		given(updateStore.update(any(), anyLong(), any(), any())).willReturn(new Store(id, "Nuevo", null, audit(4)));

		var result = put("3", "{\"name\":\"Nuevo\"}");

		assertThat(result).hasStatus(200).doesNotContainHeader("ETag")
				.bodyJson().extractingPath("$.version").isEqualTo(4);
		verify(updateStore).update(id, 3, "Nuevo", null);
	}

	@Test
	void updateWithoutIfMatchReturns428() {
		var result = mvc.put().with(admin()).uri("/api/v1/stores/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Nuevo\"}").exchange();

		assertThat(result).hasStatus(428).hasContentType(PROBLEM_JSON);
		verifyNoInteractions(updateStore);
	}

	@Test
	void emptyIfMatchCountsAsMissingAndReturns428() {
		assertThat(put("", "{\"name\":\"Nuevo\"}")).hasStatus(428).hasContentType(PROBLEM_JSON);
		verifyNoInteractions(updateStore);
	}

	@Test
	void optimisticLockingFailureOnUpdateReturns412() {
		given(updateStore.update(any(), anyLong(), any(), any())).willThrow(new OptimisticLockingFailureException("stale"));

		assertThat(put("1", "{\"name\":\"Nuevo\"}")).hasStatus(412).hasContentType(PROBLEM_JSON)
				.doesNotContainHeader("ETag");
	}

	@Test
	void optimisticLockingFailureOnDeleteReturns412() {
		doThrow(new OptimisticLockingFailureException("stale")).when(deleteStore).delete(any(), anyLong());

		assertThat(delete("1")).hasStatus(412).hasContentType(PROBLEM_JSON).doesNotContainHeader("ETag");
	}

	@Test
	void nonNumericOrNegativeIfMatchReturns400WithoutCallingTheUseCase() {
		for (String value : new String[] { "\"3\"", "*", "W/\"3\"", "abc", "3, 4", "1.5", "-1", "99999999999999999999" }) {
			assertThat(put(value, "{\"name\":\"Nuevo\"}")).as(value).hasStatus(400).hasContentType(PROBLEM_JSON);
			assertThat(delete(value)).as(value).hasStatus(400).hasContentType(PROBLEM_JSON);
		}
		verify(updateStore, never()).update(any(), anyLong(), any(), any());
		verify(deleteStore, never()).delete(any(), anyLong());
	}

	@Test
	void updateWithInvalidBodyReportsBodyFieldNotParameterName() {
		var result = put("1", "{}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("name");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("NotNull");
		verify(updateStore, never()).update(any(), anyLong(), any(), any());
	}

	@Test
	void negativeIfMatchReportsTheHeaderNameAsField() {
		var result = put("-1", "{\"name\":\"Nuevo\"}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("If-Match");
	}

	@Test
	void deleteReturns204() {
		assertThat(delete("2")).hasStatus(204);
		verify(deleteStore).delete(id, 2);
	}

	@Test
	void deleteWithoutIfMatchReturns428() {
		var result = mvc.delete().with(admin()).uri("/api/v1/stores/{id}", id).exchange();

		assertThat(result).hasStatus(428).hasContentType(PROBLEM_JSON);
		verifyNoInteractions(deleteStore);
	}

	@Test
	void deleteAcceptsJsonAcceptHeader() {
		assertThat(mvc.delete().with(admin()).uri("/api/v1/stores/{id}", id).header("If-Match", "0")
				.accept(MediaType.APPLICATION_JSON).exchange()).hasStatus(204);
	}

	@Test
	void notFoundWithJsonAcceptStillReturnsProblem() {
		doThrow(new StoreNotFoundException(id)).when(deleteStore).delete(any(), anyLong());

		var result = mvc.delete().with(admin()).uri("/api/v1/stores/{id}", id).header("If-Match", "0")
				.accept(MediaType.APPLICATION_JSON).exchange();

		assertThat(result).hasStatus(404).bodyJson().extractingPath("$.detail")
				.isEqualTo("Store not found: " + id);
	}

	@Test
	void listRejectsPageOverMaximum() {
		var result = mvc.get().with(admin()).uri("/api/v1/stores?page=1000001").exchange();

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON)
				.bodyJson().extractingPath("$.errors[0].field").isEqualTo("page");
	}

	@Test
	void listReturnsPageWithMetadata() {
		given(listStores.list(1, 2))
				.willReturn(new PageResult<>(List.of(new Store(id, "B", null, audit(0))), 1, 2, 3));

		var result = mvc.get().with(admin()).uri("/api/v1/stores?page=1&size=2").exchange();

		assertThat(result).hasStatus(200).bodyJson()
				.extractingPath("$.page.totalPages").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.page.totalElements").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.content[0].name").isEqualTo("B");
	}

	@Test
	void listUsesDefaultPagination() {
		given(listStores.list(0, 20)).willReturn(new PageResult<>(List.of(), 0, 20, 0));

		assertThat(mvc.get().with(admin()).uri("/api/v1/stores").exchange()).hasStatus(200);
	}

	@Test
	void listRejectsSizeOverMaximum() {
		var result = mvc.get().with(admin()).uri("/api/v1/stores?size=101").exchange();

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON)
				.bodyJson().extractingPath("$.errors[0].field").isEqualTo("size");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Max");
	}

	@Test
	void listRejectsNegativePage() {
		var result = mvc.get().with(admin()).uri("/api/v1/stores?page=-1").exchange();

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON)
				.bodyJson().extractingPath("$.errors[0].field").isEqualTo("page");
	}

	@Test
	void getUnknownStoreReturns404Problem() {
		given(getStore.get(id)).willThrow(new StoreNotFoundException(id));

		var result = mvc.get().with(admin()).uri("/api/v1/stores/{id}", id).exchange();

		assertThat(result).hasStatus(404).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.detail").isEqualTo("Store not found: " + id);
	}

	@Test
	void unexpectedFailureReturns500ProblemWithoutLeakingTheMessage() {
		given(getStore.get(id)).willThrow(new IllegalStateException("secret internal detail"));

		var result = mvc.get().with(admin()).uri("/api/v1/stores/{id}", id).exchange();

		assertThat(result).hasStatus(500).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.detail").isEqualTo("An unexpected error occurred.");
		assertThat(result).bodyText().doesNotContain("secret internal detail");
	}

	@Test
	void businessRuleViolationReturns409FromTheContextAdvice() {
		given(getStore.get(id)).willThrow(new StoreRuleViolation());

		var result = mvc.get().with(admin()).uri("/api/v1/stores/{id}", id).exchange();

		assertThat(result).hasStatus(409).hasContentType(PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("STORE_RULE");
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Rule violated");
		assertThat(result).bodyJson().extractingPath("$.storeId").isEqualTo(id.toString());
	}

	private class StoreRuleViolation extends BusinessRuleViolationException {

		StoreRuleViolation() {
			super("STORE_RULE", "Rule violated", Map.of("storeId", id));
		}

	}

	@Test
	void updateUnknownStoreReturns404() {
		given(updateStore.update(any(), anyLong(), any(), any())).willThrow(new StoreNotFoundException(id));

		var result = put("0", "{\"name\":\"X\"}");

		assertThat(result).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void deleteUnknownStoreReturns404() {
		doThrow(new StoreNotFoundException(id)).when(deleteStore).delete(any(), anyLong());

		assertThat(delete("0")).hasStatus(404).hasContentType(PROBLEM_JSON);
	}

	@Test
	void missingNameReturns400WithFieldErrors() {
		var result = post("{}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("name");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("NotNull");
	}

	@Test
	void blankNameReturns400WithFieldErrors() {
		given(createStore.create(any(), any())).willThrow(new InvalidStoreException("name", "Blank", "name must not be blank"));

		var result = post("{\"name\":\"   \"}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("name");
	}

	@Test
	void unicodeBlankNameReturns400WithFieldErrors() {
		given(createStore.create(any(), any())).willThrow(new InvalidStoreException("name", "Blank", "name must not be blank"));

		var result = post("{\"name\":\"\u2003\"}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("name");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Blank");
	}

	@Test
	void blankAddressReturns400WithFieldErrors() {
		given(createStore.create(any(), any())).willThrow(new InvalidStoreException("address", "Blank", "address must not be blank"));

		var result = post("{\"name\":\"X\",\"address\":\"   \"}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("address");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Blank");
	}

	@Test
	void emptyAddressReturns400WithSizeCode() {
		var result = post("{\"name\":\"X\",\"address\":\"\"}");

		assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[0].field").isEqualTo("address");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Size");
	}

	@Test
	void absentAddressIsAccepted() {
		given(createStore.create(any(), any())).willReturn(new Store(id, "X", null, audit(0)));

		assertThat(post("{\"name\":\"X\"}")).hasStatus(201);
		verify(createStore).create("X", null);
	}

	@Test
	void tooLongNameReturns400WithFieldErrors() {
		var result = post("{\"name\":\"" + "a".repeat(101) + "\"}");

		assertThat(result).hasStatus(400).hasContentType(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("name");
		assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("Size");
	}

	@Test
	void validationMessagesAreEnglishRegardlessOfAcceptLanguage() {
		var result = mvc.post().with(admin()).uri("/api/v1/stores").header("Accept-Language", "es")
				.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + "a".repeat(101) + "\"}").exchange();

		assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[0].message")
				.isEqualTo("size must be between 1 and 100");
	}

	@Test
	void parameterValidationMessagesAreEnglishRegardlessOfAcceptLanguage() {
		var result = mvc.get().with(admin()).uri("/api/v1/stores?size=101").header("Accept-Language", "es").exchange();

		assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[0].message")
				.isEqualTo("must be less than or equal to 100");
	}

	@Test
	void tooLongAddressReturns400WithFieldErrors() {
		var result = post("{\"name\":\"X\",\"address\":\"" + "a".repeat(256) + "\"}");

		assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[0].field").isEqualTo("address");
	}

	@Test
	void malformedJsonReturns400Problem() {
		assertThat(post("{\"name\":")).hasStatus(400).hasContentType(PROBLEM_JSON);
	}

	@Test
	void nonUuidIdReturns400Problem() {
		assertThat(mvc.get().with(admin()).uri("/api/v1/stores/not-a-uuid").exchange())
				.hasStatus(400).hasContentType(PROBLEM_JSON);
	}

	private MvcTestResult put(String ifMatch, String json) {
		return mvc.put().with(admin()).uri("/api/v1/stores/{id}", id).header("If-Match", ifMatch)
				.contentType(MediaType.APPLICATION_JSON).content(json).exchange();
	}

	private MvcTestResult delete(String ifMatch) {
		return mvc.delete().with(admin()).uri("/api/v1/stores/{id}", id).header("If-Match", ifMatch).exchange();
	}

	private MvcTestResult post(String json) {
		return mvc.post().with(admin()).uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
	}

	@Test
	void requestWithoutTokenReturns401Problem() {
		var result = mvc.get().uri("/api/v1/stores").exchange();

		assertThat(result).hasStatus(401).hasContentType("application/problem+json")
				.hasHeader("WWW-Authenticate", "Bearer");
	}

	@Test
	void managerCannotCreateStore() {
		var result = mvc.post().with(manager()).uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Centro\"}").exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(createStore);
	}

	@Test
	void managerCannotUpdateStore() {
		var result = mvc.put().with(manager()).uri("/api/v1/stores/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70").header("If-Match", "0").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Centro\"}").exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(updateStore);
	}

	@Test
	void managerCannotDeleteStore() {
		var result = mvc.delete().with(manager()).uri("/api/v1/stores/0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70").header("If-Match", "0").exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(deleteStore);
	}

	@Test
	void userWithoutKnownRolesCannotListStores() {
		var result = mvc.get().with(withoutKnownRoles()).uri("/api/v1/stores").exchange();

		assertThat(result).hasStatus(403).hasContentType("application/problem+json");
		verifyNoInteractions(listStores);
	}

	@Test
	void managerCanListStores() {
		given(listStores.list(anyInt(), anyInt()))
				.willReturn(new PageResult<>(List.of(), 0, 20, 0));

		assertThat(mvc.get().with(manager()).uri("/api/v1/stores").exchange()).hasStatusOk();
	}

}
