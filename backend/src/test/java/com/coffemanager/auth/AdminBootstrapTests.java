package com.coffemanager.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.support.PostgresTestConfig;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
@TestPropertySource(properties = {
		"app.bootstrap-admin.email=boss@coffeeshop.local",
		"app.bootstrap-admin.password=bootstrap-admin-secret-123"
})
class AdminBootstrapTests {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserAccountRepository userAccountRepository;

	@Test
	void initialAdminIsCreatedFromEnvAndCanLogIn() throws Exception {
		UserAccount admin = userAccountRepository.findByEmailIgnoreCase("boss@coffeeshop.local").orElseThrow();
		assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
		assertThat(admin.isEmailVerified()).isTrue();
		assertThat(admin.getPasswordHash()).startsWith("$argon2id$");

		Cookie csrf = mockMvc.perform(get("/api/v1/auth/csrf"))
				.andExpect(status().isNoContent())
				.andReturn()
				.getResponse()
				.getCookie("XSRF-TOKEN");
		assertThat(csrf).isNotNull();

		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf.getValue()))
						.header("X-XSRF-TOKEN", csrf.getValue())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"boss@coffeeshop.local","password":"bootstrap-admin-secret-123"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("boss@coffeeshop.local"))
				.andExpect(jsonPath("$.role").value("ADMIN"));
	}
}
