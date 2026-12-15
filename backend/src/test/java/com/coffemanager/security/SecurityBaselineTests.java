package com.coffemanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.coffemanager.support.PostgresTestConfig;

import jakarta.servlet.http.Cookie;

/** Proves the step 2a security baseline. If one of these fails, a protection is missing. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class SecurityBaselineTests {

	@Autowired
	MockMvc mockMvc;

	@Test
	void anonymousRequestToAnyApiPathGets401Json() throws Exception {
		mockMvc.perform(get("/api/v1/anything"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.error").value("unauthorized"));
	}

	@Test
	@WithMockUser
	void loggedInPostWithoutCsrfTokenIsRejected() throws Exception {
		mockMvc.perform(post("/api/v1/anything"))
				.andExpect(status().isForbidden());
	}

	@Test
	@WithMockUser
	void loggedInPostWithTheTokenAngularWouldSendGetsPastTheCsrfCheck() throws Exception {
		// Behave like the real frontend: first request gets the cookie, later POSTs echo it in a header.
		// We deliberately do NOT use Spring's csrf() test helper: it permanently swaps the app's CSRF
		// token store for a session-based one, which would break the cookie test depending on test order.
		Cookie issued = mockMvc.perform(get("/actuator/health")).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(issued).isNotNull();
		String token = issued.getValue();

		// 404 (not 403) proves the CSRF check passed and only the missing route is left.
		mockMvc.perform(post("/api/v1/anything")
						.cookie(new Cookie("XSRF-TOKEN", token))
						.header("X-XSRF-TOKEN", token))
				.andExpect(status().isNotFound());
	}

	@Test
	@WithMockUser
	void loggedInPostWithAWrongCsrfTokenIsRejected() throws Exception {
		mockMvc.perform(post("/api/v1/anything")
						.cookie(new Cookie("XSRF-TOKEN", "the-real-token"))
						.header("X-XSRF-TOKEN", "a-forged-token"))
				.andExpect(status().isForbidden());
	}

	@Test
	void csrfCookieIsIssuedAndReadableByJavaScript() throws Exception {
		MvcResult result = mockMvc.perform(get("/actuator/health")).andReturn();

		Cookie csrfCookie = result.getResponse().getCookie("XSRF-TOKEN");

		assertThat(csrfCookie).isNotNull();
		assertThat(csrfCookie.getValue()).isNotBlank();
		assertThat(csrfCookie.isHttpOnly()).isFalse(); // Angular's JavaScript must be able to read it
		assertThat(csrfCookie.getAttribute("SameSite")).isEqualTo("Strict");
	}

	@Test
	void securityHeadersArePresent() throws Exception {
		mockMvc.perform(get("/actuator/health").secure(true))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"))
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("Content-Security-Policy",
						"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"))
				.andExpect(header().string("Strict-Transport-Security",
						containsString("max-age=31536000")));
	}
}
