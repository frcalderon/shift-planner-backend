package com.frcalderon.shiftplanner;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class CorsIT {

	@Autowired
	private MockMvc mvc;

	@Test
	void preflightFromAllowedOriginSucceeds() throws Exception {
		mvc.perform(options("/api/v1/stores")
						.header("Origin", "http://localhost:5173")
						.header("Access-Control-Request-Method", "PUT")
						.header("Access-Control-Request-Headers", "authorization,content-type,if-match"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
	}

	@Test
	void preflightFromOtherOriginIsRejected() throws Exception {
		mvc.perform(options("/api/v1/stores")
						.header("Origin", "http://evil.example")
						.header("Access-Control-Request-Method", "GET"))
				.andExpect(status().isForbidden());
	}

}
