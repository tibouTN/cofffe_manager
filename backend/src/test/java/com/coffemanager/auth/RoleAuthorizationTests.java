package com.coffemanager.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.repository.AuthTokenRepository;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.auth.service.AdminUserService;
import com.coffemanager.support.PostgresTestConfig;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class RoleAuthorizationTests {

	private static final String PASSWORD = "correct-horse-battery-staple";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserAccountRepository userAccountRepository;

	@Autowired
	AuthTokenRepository authTokenRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	AdminUserService adminUserService;

	@BeforeEach
	void cleanUsers() {
		authTokenRepository.deleteAll();
		userAccountRepository.deleteAll();
	}

	@Test
	void anonymousCannotAccessAdminUsersEndpoints() throws Exception {
		String csrf = fetchCsrfToken();

		mockMvc.perform(get("/api/v1/admin/users"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error").value("unauthorized"));

		mockMvc.perform(post("/api/v1/admin/users")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"staff@example.com","password":"%s","role":"STAFF"}
								""".formatted(PASSWORD)))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(patch("/api/v1/admin/users/1/status")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"enabled":false}
								"""))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void customerAndStaffAreForbiddenFromAdminUsersEndpoints() throws Exception {
		UserAccount customer = saveUser("customer@example.com", Role.CUSTOMER);
		saveUser("staff@example.com", Role.STAFF);

		MockHttpSession customerSession = login("customer@example.com");
		MockHttpSession staffSession = login("staff@example.com");
		String csrf = fetchCsrfToken();

		for (MockHttpSession session : new MockHttpSession[] {customerSession, staffSession}) {
			mockMvc.perform(get("/api/v1/admin/users").session(session))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.error").value("forbidden"));

			mockMvc.perform(post("/api/v1/admin/users")
							.session(session)
							.cookie(new Cookie("XSRF-TOKEN", csrf))
							.header("X-XSRF-TOKEN", csrf)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"email":"newstaff@example.com","password":"%s","role":"STAFF"}
									""".formatted(PASSWORD)))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.error").value("forbidden"));

			mockMvc.perform(patch("/api/v1/admin/users/" + customer.getId() + "/status")
							.session(session)
							.cookie(new Cookie("XSRF-TOKEN", csrf))
							.header("X-XSRF-TOKEN", csrf)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"enabled":false}
									"""))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.error").value("forbidden"));
		}
	}

	@Test
	void adminCanCreateStaffListUsersAndDisableAccountRevokingSession() throws Exception {
		UserAccount admin = saveUser("admin@example.com", Role.ADMIN);
		MockHttpSession adminSession = login("admin@example.com");
		String csrf = fetchCsrfToken();

		// Create STAFF user.
		mockMvc.perform(post("/api/v1/admin/users")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "email":"Barista@Example.com",
								  "password":"%s",
								  "role":"STAFF",
								  "fullName":"Youssef",
								  "phone":"+21620111222"
								}
								""".formatted(PASSWORD)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value("barista@example.com"))
				.andExpect(jsonPath("$.role").value("STAFF"))
				.andExpect(jsonPath("$.emailVerified").value(true))
				.andExpect(jsonPath("$.enabled").value(true))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		UserAccount staff = userAccountRepository.findByEmailIgnoreCase("barista@example.com").orElseThrow();

		// Duplicate email and non-staff/admin role are rejected.
		mockMvc.perform(post("/api/v1/admin/users")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"barista@example.com","password":"%s","role":"STAFF"}
								""".formatted(PASSWORD)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("email_already_exists"));

		mockMvc.perform(post("/api/v1/admin/users")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"cust@example.com","password":"%s","role":"CUSTOMER"}
								""".formatted(PASSWORD)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("invalid_staff_role"));

		// Pagination enforces max page size (50).
		mockMvc.perform(get("/api/v1/admin/users?page=0&size=51").session(adminSession))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("validation_failed"));

		mockMvc.perform(get("/api/v1/admin/users?page=0&size=10").session(adminSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.items[1].email").value("barista@example.com"));

		// Staff user logs in and can read /me.
		MockHttpSession staffSession = login("barista@example.com");
		mockMvc.perform(get("/api/v1/auth/me").session(staffSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("STAFF"));

		// Admin disables staff -> existing staff session is revoked immediately and login fails.
		mockMvc.perform(patch("/api/v1/admin/users/" + staff.getId() + "/status")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"enabled":false}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false));

		mockMvc.perform(get("/api/v1/auth/me").session(staffSession))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"barista@example.com","password":"%s"}
								""".formatted(PASSWORD)))
				.andExpect(status().isUnauthorized());

		// Admin cannot disable their own account.
		mockMvc.perform(patch("/api/v1/admin/users/" + admin.getId() + "/status")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"enabled":false}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("cannot_disable_self"));
	}

	@Test
	@WithMockUser(roles = "CUSTOMER")
	void customerRoleIsBlockedAtServiceLayerByPreAuthorize() {
		assertThatThrownBy(() -> adminUserService.listUsers(0, 10))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	@WithMockUser(roles = "STAFF")
	void staffRoleIsBlockedAtServiceLayerByPreAuthorize() {
		assertThatThrownBy(() -> adminUserService.listUsers(0, 10))
				.isInstanceOf(AccessDeniedException.class);
	}

	private UserAccount saveUser(String email, Role role) {
		return userAccountRepository.save(new UserAccount(
				email,
				passwordEncoder.encode(PASSWORD),
				role,
				"Test User",
				null,
				true));
	}

	private MockHttpSession login(String email) throws Exception {
		String csrf = fetchCsrfToken();
		MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"%s","password":"%s"}
								""".formatted(email, PASSWORD)))
				.andExpect(status().isOk())
				.andReturn();
		MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
		assertThat(session).isNotNull();
		return session;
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
