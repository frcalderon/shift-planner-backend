package com.frcalderon.shiftplanner.store.infrastructure.adapter.in.rest;

import static com.frcalderon.shiftplanner.TestJwts.admin;
import static com.frcalderon.shiftplanner.TestJwts.manager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.frcalderon.shiftplanner.shared.infrastructure.config.SecurityConfig;
import com.frcalderon.shiftplanner.store.application.usecase.AssignManagerStoresUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.GetManagerStoresUseCase;
import com.frcalderon.shiftplanner.store.application.usecase.ListManagersUseCase;
import com.frcalderon.shiftplanner.store.domain.Manager;
import com.frcalderon.shiftplanner.store.domain.ManagerId;
import com.frcalderon.shiftplanner.store.domain.exception.ManagerDirectoryUnavailableException;
import com.frcalderon.shiftplanner.store.domain.exception.ManagerNotFoundException;

@WebMvcTest(ManagerController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class ManagerControllerTest {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private ListManagersUseCase listManagers;

	@MockitoBean
	private GetManagerStoresUseCase getManagerStores;

	@MockitoBean
	private AssignManagerStoresUseCase assignManagerStores;

	private final UUID store = UUID.randomUUID();

	@Test
	void adminListsManagers() {
		given(listManagers.list()).willReturn(List.of(new Manager(new ManagerId("m1"), "ana", "Ana", null, "a@x.com")));

		var result = mvc.get().with(admin()).uri("/api/v1/managers").exchange();

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$[0].id").isEqualTo("m1");
		assertThat(result).bodyJson().extractingPath("$[0].username").isEqualTo("ana");
	}

	@Test
	void adminReplacesTheStores() {
		given(assignManagerStores.assign(new ManagerId("m1"), Set.of(store))).willReturn(Set.of(store));

		var result = mvc.put().with(admin()).uri("/api/v1/managers/m1/stores").contentType(MediaType.APPLICATION_JSON)
				.content("{\"storeIds\":[\"" + store + "\"]}").exchange();

		assertThat(result).hasStatus(200).bodyJson().extractingPath("$.storeIds[0]").isEqualTo(store.toString());
		verify(assignManagerStores).assign(new ManagerId("m1"), Set.of(store));
	}

	@Test
	void adminReadsTheStores() {
		given(getManagerStores.get(new ManagerId("m1"))).willReturn(Set.of(store));

		assertThat(mvc.get().with(admin()).uri("/api/v1/managers/m1/stores").exchange()).hasStatus(200).bodyJson()
				.extractingPath("$.managerId").isEqualTo("m1");
	}

	@Test
	void unknownManagerIs404() {
		given(assignManagerStores.assign(new ManagerId("zz"), Set.of()))
				.willThrow(new ManagerNotFoundException(new ManagerId("zz")));

		var result = mvc.put().with(admin()).uri("/api/v1/managers/zz/stores").contentType(MediaType.APPLICATION_JSON)
				.content("{\"storeIds\":[]}").exchange();

		assertThat(result).hasStatus(404).hasContentTypeCompatibleWith(PROBLEM_JSON);
	}

	@Test
	void missingStoreIdsIs400() {
		var result = mvc.put().with(admin()).uri("/api/v1/managers/m1/stores").contentType(MediaType.APPLICATION_JSON)
				.content("{}").exchange();

		assertThat(result).hasStatus(400);
		verifyNoInteractions(assignManagerStores);
	}

	@Test
	void directoryOutageIs503WithAGenericDetail() {
		given(listManagers.list()).willThrow(new ManagerDirectoryUnavailableException(new RuntimeException("secret host")));

		var result = mvc.get().with(admin()).uri("/api/v1/managers").exchange();

		assertThat(result).hasStatus(503).hasContentTypeCompatibleWith(PROBLEM_JSON).bodyJson()
				.extractingPath("$.detail").isEqualTo("The identity provider is temporarily unavailable.");
	}

	@Test
	void managersCannotUseTheseEndpoints() {
		assertThat(mvc.get().with(manager()).uri("/api/v1/managers").exchange()).hasStatus(403);
		assertThat(mvc.put().with(manager()).uri("/api/v1/managers/m1/stores").contentType(MediaType.APPLICATION_JSON)
				.content("{\"storeIds\":[]}").exchange()).hasStatus(403);
		verifyNoInteractions(listManagers, assignManagerStores);
	}

	@Test
	void anonymousIs401() {
		assertThat(mvc.get().uri("/api/v1/managers").exchange()).hasStatus(401);
	}

	@Test
	void aNullStoreIdIs400WithTheField() {
		given(assignManagerStores.assign(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.willThrow(new com.frcalderon.shiftplanner.store.domain.exception.InvalidManagerException("storeIds",
						"NotNull", "Store ids must not be null"));

		var result = mvc.put().with(admin()).uri("/api/v1/managers/m1/stores").contentType(MediaType.APPLICATION_JSON)
				.content("{\"storeIds\":[null]}").exchange();

		assertThat(result).hasStatus(400).hasContentTypeCompatibleWith(PROBLEM_JSON).bodyJson()
				.extractingPath("$.errors[0].field").isEqualTo("storeIds");
	}

	@Test
	void anInvalidManagerIdIs400() {
		var result = mvc.get().with(admin()).uri("/api/v1/managers/{id}/stores", "a".repeat(300)).exchange();

		assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[0].field").isEqualTo("managerId");
	}

}
