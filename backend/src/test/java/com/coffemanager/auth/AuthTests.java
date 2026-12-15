package com.coffemanager.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.support.PostgresTestConfig;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class AuthTests {

	private static final String VALID_PASSWORD = "correct-horse-battery-staple";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserAccountRepository userAccountRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@BeforeEach
	void cleanUsers() {
		userAccountRepository.deleteAll();
	}

	@Test
	void verifiedUserCanLogInReadMeAndLogOut() throws Exception {
		UserAccount saved = createUser("alice@example.com", Role.CUSTOMER, true, true);
		assertThat(saved.getPasswordHash()).startsWith("$argon2id$");

		String csrfToken = fetchCsrfToken();

		MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrfToken))
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"Alice@Example.com","password":"%s"}
								""".formatted(VALID_PASSWORD)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("alice@example.com"))
				.andExpect(jsonPath("$.role").value("CUSTOMER"))
				.andExpect(jsonPath("$.emailVerified").value(true))
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andReturn();

		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertThat(session).isNotNull();

		mockMvc.perform(get("/api/v1/auth/me").session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("alice@example.com"))
				.andExpect(jsonPath("$.role").value("CUSTOMER"));

		String nextCsrf = fetchCsrfToken();
		mockMvc.perform(post("/api/v1/auth/logout")
						.session(session)
						.cookie(new Cookie("XSRF-TOKEN", nextCsrf))
						.header("X-XSRF-TOKEN", nextCsrf))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/v1/auth/me").session(session))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void loginRotatesSessionIdToPreventSessionFixation() throws Exception {
		createUser("bob@example.com", Role.CUSTOMER, true, true);
		MockHttpSession preLoginSession = new MockHttpSession();
		String preLoginSessionId = preLoginSession.getId();
		String csrfToken = fetchCsrfToken();

		MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
						.session(preLoginSession)
						.cookie(new Cookie("XSRF-TOKEN", csrfToken))
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"bob@example.com","password":"%s"}
								""".formatted(VALID_PASSWORD)))
				.andExpect(status().isOk())
				.andReturn();

		MockHttpSession postLoginSession = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertThat(postLoginSession).isNotNull();
		assertThat(postLoginSession.getId()).isNotEqualTo(preLoginSessionId);
	}

	@Test
	void loginWithoutCsrfTokenIsRejected() throws Exception {
		createUser("carol@example.com", Role.CUSTOMER, true, true);

		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"carol@example.com","password":"%s"}
								""".formatted(VALID_PASSWORD)))
				.andExpect(status().isForbidden());
	}

	@Test
	void wrongPasswordUnknownEmailAndUnverifiedAccountReturnSameGeneric401() throws Exception {
		createUser("verified@example.com", Role.CUSTOMER, true, true);
		createUser("unverified@example.com", Role.CUSTOMER, false, true);
		createUser("disabled@example.com", Role.CUSTOMER, true, false);
		String csrfToken = fetchCsrfToken();

		// Wrong password
		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrfToken))
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"verified@example.com","password":"wrong-password-123"}
								"""))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error").value("invalid_credentials"));

		// Unknown email
		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrfToken))
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"nobody@example.com","password":"%s"}
								""".formatted(VALID_PASSWORD)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error").value("invalid_credentials"));

		// Unverified account
		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrfToken))
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"unverified@example.com","password":"%s"}
								""".formatted(VALID_PASSWORD)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error").value("invalid_credentials"));

		// Disabled account
		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrfToken))
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"disabled@example.com","password":"%s"}
								""".formatted(VALID_PASSWORD)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error").value("invalid_credentials"));
	}

	@Test
	void loginRejectsUnknownJsonFields() throws Exception {
		String csrfToken = fetchCsrfToken();

		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrfToken))
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"alice@example.com","password":"%s","role":"ADMIN"}
								""".formatted(VALID_PASSWORD)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("invalid_request"));
	}

	private UserAccount createUser(String email, Role role, boolean emailVerified, boolean enabled) {
		UserAccount account = new UserAccount(
				email,
				passwordEncoder.encode(VALID_PASSWORD),
				role,
				"Test User",
				null,
				emailVerified);
		account.setEnabled(enabled);
		return userAccountRepository.save(account);
	}

	private String fetchCsrfToken() throws Exception {
		Cookie cookie = mockMvc.perform(get("/api/v1/auth/csrf"))
				.andExpect(status().isNoContent())
				.andReturn()
				.getResponse()
				.getCookie("XSRF-TOKEN");
		assertThat(cookie).isNotNull();
		return cookie.getValue();
	}
}
