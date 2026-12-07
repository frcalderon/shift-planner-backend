package com.frcalderon.shiftplanner.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.TestTokens;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class StoreApiIT {

	@Autowired
	private RestTestClient client;

	@Autowired
	private TestTokens tokens;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void authenticateAsAdmin() {
		client = client.mutate().defaultHeaders(tokens.asAdmin()).build();
	}

	@BeforeEach
	void cleanStores() {
		jdbc.execute("truncate table stores cascade");
	}

	@Test
	void fullLifecycle() {
		var created = client.post().uri("/api/v1/stores")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"ApiIT Zeta\",\"address\":\"Calle 1\"}")
				.exchange()
				.expectStatus().isCreated()
				.expectHeader().doesNotExist("Location")
				.expectHeader().doesNotExist("ETag")
				.expectBody()
				.jsonPath("$.name").isEqualTo("ApiIT Zeta")
				.jsonPath("$.version").isEqualTo(0)
				.returnResult();
		var id = UUID.fromString(field(created.getResponseBodyContent(), "id"));
		assertThat(id.version()).isEqualTo(7);
		var location = URI.create("/api/v1/stores/" + id);

		client.get().uri(location).exchange()
				.expectStatus().isOk()
				.expectHeader().doesNotExist("ETag")
				.expectBody()
				.jsonPath("$.address").isEqualTo("Calle 1")
				.jsonPath("$.version").isEqualTo(0);

		client.get().uri("/api/v1/stores?page=0&size=1").exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.content.length()").isEqualTo(1)
				.jsonPath("$.content[0].version").isEqualTo(0)
				.jsonPath("$.page.size").isEqualTo(1)
				.jsonPath("$.page.number").isEqualTo(0);

		client.put().uri(location)
				.header("If-Match", "0")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"ApiIT Alfa\"}")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.name").isEqualTo("ApiIT Alfa")
				.jsonPath("$.address").doesNotExist()
				.jsonPath("$.version").isEqualTo(1);

		put(location, "0", "ApiIT Beta").expectStatus().isEqualTo(412)
				.expectHeader().contentTypeCompatibleWith("application/problem+json");

		delete(location, "1").expectStatus().isNoContent();

		client.get().uri(location).exchange()
				.expectStatus().isNotFound()
				.expectHeader().contentTypeCompatibleWith("application/problem+json");
		delete(location, "1").expectStatus().isNotFound();
	}

	@Test
	void listIsPagedAndSortedByName() {
		for (var name : new String[] { "PageIT C", "PageIT A", "PageIT B" }) {
			create(name);
		}

		client.get().uri("/api/v1/stores?size=2").exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.content.length()").isEqualTo(2)
				.jsonPath("$.content[0].name").isEqualTo("PageIT A")
				.jsonPath("$.content[1].name").isEqualTo("PageIT B")
				.jsonPath("$.page.totalElements").isEqualTo(3)
				.jsonPath("$.page.totalPages").isEqualTo(2);

		client.get().uri("/api/v1/stores?size=2&page=1").exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.content.length()").isEqualTo(1)
				.jsonPath("$.content[0].name").isEqualTo("PageIT C");
	}

	@Test
	void auditFieldsAreFilledAndOnlyUpdatedOnesChange() {
		var location = create("Audit A");
		var created = client.get().uri(location).exchange().expectStatus().isOk()
				.expectBody()
				.jsonPath("$.createdBy").isEqualTo(TestTokens.ADMIN_USERNAME)
				.jsonPath("$.updatedBy").isEqualTo(TestTokens.ADMIN_USERNAME)
				.returnResult();
		var createdAt = instant(created.getResponseBodyContent(), "createdAt");
		var updatedAt = instant(created.getResponseBodyContent(), "updatedAt");
		assertThat(updatedAt).isEqualTo(createdAt);

		var noop = put(location, "0", "Audit A").expectStatus().isOk().expectBody()
				.jsonPath("$.version").isEqualTo(0).returnResult();
		assertThat(instant(noop.getResponseBodyContent(), "createdAt")).isEqualTo(createdAt);
		assertThat(instant(noop.getResponseBodyContent(), "updatedAt")).isEqualTo(updatedAt);

		var changed = put(location, "0", "Audit B").expectStatus().isOk().expectBody()
				.jsonPath("$.version").isEqualTo(1).returnResult();
		assertThat(instant(changed.getResponseBodyContent(), "createdAt")).isEqualTo(createdAt);
		assertThat(instant(changed.getResponseBodyContent(), "updatedAt")).isAfter(updatedAt);
		client.get().uri(location).exchange().expectBody()
				.jsonPath("$.createdBy").isEqualTo(TestTokens.ADMIN_USERNAME)
				.jsonPath("$.updatedBy").isEqualTo(TestTokens.ADMIN_USERNAME);
	}

	@Test
	void listWithEqualNamesIsOrderedById() {
		for (int i = 0; i < 5; i++) {
			create("Same");
		}

		var body = client.get().uri("/api/v1/stores").exchange().expectStatus().isOk()
				.expectBody(String.class).returnResult().getResponseBody();
		var ids = Pattern.compile("\"id\":\"([0-9a-f-]{36})\"").matcher(body).results()
				.map(match -> match.group(1)).toList();
		assertThat(ids).hasSize(5).isSorted();
	}

	@Test
	void putRequiresIfMatch() {
		var location = create("Lock A");

		client.put().uri(location)
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"Lock B\"}")
				.exchange()
				.expectStatus().isEqualTo(428)
				.expectHeader().contentTypeCompatibleWith("application/problem+json");
	}

	@Test
	void putWithStaleIfMatchReturns412AndKeepsStore() {
		var location = create("Lock A");
		put(location, "0", "Lock B").expectStatus().isOk();

		put(location, "0", "Lock C")
				.expectStatus().isEqualTo(412)
				.expectHeader().contentTypeCompatibleWith("application/problem+json")
				.expectHeader().doesNotExist("ETag");

		client.get().uri(location).exchange()
				.expectBody().jsonPath("$.name").isEqualTo("Lock B").jsonPath("$.version").isEqualTo(1);
	}

	@Test
	void putWithMatchingIfMatchChainsVersions() {
		var location = create("Lock A");

		put(location, "0", "Lock B").expectStatus().isOk().expectBody().jsonPath("$.version").isEqualTo(1);
		put(location, "1", "Lock C").expectStatus().isOk().expectBody().jsonPath("$.version").isEqualTo(2);
	}

	@Test
	void putRejectsNonNumericAndNegativeIfMatch() {
		var location = create("Lock A");

		for (var value : new String[] { "\"0\"", "*", "W/\"0\"", "abc", "0, 1", "-1", "1.5" }) {
			put(location, value, "Lock B").expectStatus().isBadRequest()
					.expectHeader().contentTypeCompatibleWith("application/problem+json");
			delete(location, value).expectStatus().isBadRequest();
		}
		client.get().uri(location).exchange().expectBody().jsonPath("$.name").isEqualTo("Lock A");
	}

	@Test
	void notFoundIsReportedBeforeInvalidBodyAndInvalidBodyBeforeStaleVersion() {
		var location = create("Lock A");

		put(URI.create("/api/v1/stores/" + UUID.randomUUID()), "9", " ").expectStatus().isNotFound();
		put(location, "9", " ").expectStatus().isBadRequest();
		put(location, "9", "Lock B").expectStatus().isEqualTo(412);
	}

	@Test
	void deleteRequiresIfMatch() {
		var location = create("Lock A");

		client.delete().uri(location).exchange()
				.expectStatus().isEqualTo(428)
				.expectHeader().contentTypeCompatibleWith("application/problem+json");
		client.get().uri(location).exchange().expectStatus().isOk();
	}

	@Test
	void deleteWithStaleIfMatchReturns412AndKeepsStore() {
		var location = create("Lock A");
		put(location, "0", "Lock B").expectStatus().isOk();

		delete(location, "0").expectStatus().isEqualTo(412)
				.expectHeader().contentTypeCompatibleWith("application/problem+json");
		client.get().uri(location).exchange().expectStatus().isOk();
	}

	@Test
	void deleteWithMatchingIfMatchReturns204() {
		var location = create("Lock A");

		delete(location, "0").expectStatus().isNoContent();

		client.get().uri(location).exchange().expectStatus().isNotFound();
	}

	@Test
	void deleteOfUnknownStoreReturns404EvenWithIfMatch() {
		delete(URI.create("/api/v1/stores/" + UUID.randomUUID()), "0").expectStatus().isNotFound();
	}

	@Test
	void putOnUnknownStoreReturns404EvenWithIfMatch() {
		put(URI.create("/api/v1/stores/" + UUID.randomUUID()), "0", "X").expectStatus().isNotFound();
	}

	@Test
	void errorMessagesAreEnglishRegardlessOfAcceptLanguage() {
		client.post().uri("/api/v1/stores")
				.header("Accept-Language", "es")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + "a".repeat(101) + "\"}")
				.exchange()
				.expectStatus().isBadRequest()
				.expectBody()
				.jsonPath("$.errors[0].message").isEqualTo("size must be between 1 and 100");
		client.get().uri("/api/v1/stores?size=101")
				.header("Accept-Language", "es")
				.exchange()
				.expectStatus().isBadRequest()
				.expectBody()
				.jsonPath("$.errors[0].message").isEqualTo("must be less than or equal to 100");
	}

	@Test
	void blankNameReturns400WithErrors() {
		client.post().uri("/api/v1/stores")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\" \"}")
				.exchange()
				.expectStatus().isBadRequest()
				.expectHeader().contentTypeCompatibleWith("application/problem+json")
				.expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("name")
				.jsonPath("$.errors[0].code").isEqualTo("Blank");
	}

	@Test
	void nullCharacterInNameReturns400InsteadOfReachingTheDatabase() {
		client.post().uri("/api/v1/stores")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"a\\u0000b\"}")
				.exchange()
				.expectStatus().isBadRequest()
				.expectHeader().contentTypeCompatibleWith("application/problem+json")
				.expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("name")
				.jsonPath("$.errors[0].code").isEqualTo("InvalidCharacter");
	}

	@Test
	void absentAddressIsValidAndBlankOrEmptyAddressIsRejected() {
		client.post().uri("/api/v1/stores")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"X\"}")
				.exchange()
				.expectStatus().isCreated()
				.expectBody().jsonPath("$.address").doesNotExist();
		client.post().uri("/api/v1/stores")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"X\",\"address\":\"   \"}")
				.exchange()
				.expectStatus().isBadRequest()
				.expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("address")
				.jsonPath("$.errors[0].code").isEqualTo("Blank");
		client.post().uri("/api/v1/stores")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"X\",\"address\":\"\"}")
				.exchange()
				.expectStatus().isBadRequest()
				.expectBody()
				.jsonPath("$.errors[0].field").isEqualTo("address")
				.jsonPath("$.errors[0].code").isEqualTo("Size");
	}

	private static Instant instant(byte[] body, String field) {
		var matcher = Pattern.compile("\"" + field + "\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return Instant.parse(matcher.group(1));
	}

	private static String field(byte[] body, String field) {
		var matcher = Pattern.compile("\"" + field + "\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

	private URI create(String name) {
		var body = client.post().uri("/api/v1/stores")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\"}")
				.exchange().expectStatus().isCreated()
				.expectBody().returnResult().getResponseBodyContent();
		return URI.create("/api/v1/stores/" + field(body, "id"));
	}

	private RestTestClient.ResponseSpec delete(URI location, String ifMatch) {
		return client.delete().uri(location).header("If-Match", ifMatch).exchange();
	}

	private RestTestClient.ResponseSpec put(URI location, String ifMatch, String name) {
		return client.put().uri(location)
				.header("If-Match", ifMatch)
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\"}")
				.exchange();
	}

}
