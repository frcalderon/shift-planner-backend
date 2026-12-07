package com.frcalderon.shiftplanner.shared.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class CorsConfigTest {

	private final CorsConfig config = new CorsConfig();

	@Test
	void appliesOnlyToApiPaths() {
		var source = config.corsConfigurationSource(new CorsProperties(List.of("http://localhost:5173")));

		var api = source.getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/v1/stores"));
		assertThat(api).isNotNull();
		assertThat(api.getAllowedOrigins()).containsExactly("http://localhost:5173");
		assertThat(api.getAllowedMethods()).containsExactly("GET", "POST", "PUT", "DELETE", "OPTIONS");
		assertThat(api.getAllowedHeaders()).containsExactly("Authorization", "Content-Type", "If-Match");

		assertThat(source.getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/actuator/health"))).isNull();
	}

}
