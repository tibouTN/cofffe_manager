package com.coffemanager.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import com.coffemanager.support.PostgresTestConfig;

/** With no allowed origins configured (the base config), no other website can use the API. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class CorsDefaultDenyTests {

	@Autowired
	MockMvc mockMvc;

	@Test
	void preflightFromAnyOtherWebsiteIsRejected() throws Exception {
		mockMvc.perform(options("/api/v1/anything")
						.header(HttpHeaders.ORIGIN, "https://evil.example")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}
}
