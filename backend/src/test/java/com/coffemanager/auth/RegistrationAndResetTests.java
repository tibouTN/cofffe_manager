package com.coffemanager.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.coffemanager.auth.domain.AuthToken;
import com.coffemanager.auth.domain.AuthTokenType;
import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.mail.AuthEmailSender;
import com.coffemanager.auth.repository.AuthTokenRepository;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.support.PostgresTestConfig;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfig.class, RegistrationAndResetTests.CapturingMailConfig.class})
class RegistrationAndResetTests {

	private static final String PASSWORD_1 = "first-secret-password-123";
	private static final String PASSWORD_2 = "second-secret-password-456";

	@TestConfiguration(proxyBeanMethods = false)
	static class CapturingMailConfig {

		@Bean
		@Primary
		CapturingEmailSender capturingEmailSender() {
			return new CapturingEmailSender();
		}
	}

	static class CapturingEmailSender implements AuthEmailSender {
		record SentEmail(String kind, String recipient, String rawToken) {
		}

		final List<SentEmail> sent = new ArrayList<>();

		@Override
		public void sendVerificationEmail(String recipientEmail, String rawToken) {
			sent.add(new SentEmail("VERIFY", recipientEmail, rawToken));
		}

		@Override
		public void sendPasswordResetEmail(String recipientEmail, String rawToken) {
			sent.add(new SentEmail("RESET", recipientEmail, rawToken));
		}

		void clear() {
			sent.clear();
		}
	}

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserAccountRepository userAccountRepository;

	@Autowired
	AuthTokenRepository authTokenRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	CapturingEmailSender emailSender;

	@BeforeEach
	void resetState() {
		authTokenRepository.deleteAll();
		userAccountRepository.deleteAll();
		emailSender.clear();
	}

	@Test
	void customerCanRegisterVerifyEmailAndLogInAndTokenIsHashedAndSingleUse() throws Exception {
		String csrf = fetchCsrfToken();

		mockMvc.perform(post("/api/v1/auth/register")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "email":"NewUser@Example.com",
								  "password":"%s",
								  "fullName":"Amira Ben Ali",
								  "phone":"+21620000000"
								}
								""".formatted(PASSWORD_1)))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").exists());

		UserAccount saved = userAccountRepository.findByEmailIgnoreCase("newuser@example.com").orElseThrow();
		assertThat(saved.getRole()).isEqualTo(Role.CUSTOMER);
		assertThat(saved.isEmailVerified()).isFalse();
		assertThat(saved.getFullName()).isEqualTo("Amira Ben Ali");
		assertThat(saved.getPasswordHash()).startsWith("$argon2id$");

		assertThat(emailSender.sent).hasSize(1);
		String rawToken = emailSender.sent.getFirst().rawToken();

		// Stored token must be a SHA-256 hash, never the raw token sent by email.
		String expectedHash = sha256Hex(rawToken);
		AuthToken storedToken = authTokenRepository
				.findByTokenHashAndTokenType(expectedHash, AuthTokenType.EMAIL_VERIFICATION)
				.orElseThrow();
		assertThat(storedToken.getTokenHash()).isNotEqualTo(rawToken);

		// Cannot log in before verifying email.
		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"newuser@example.com","password":"%s"}
								""".formatted(PASSWORD_1)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error").value("invalid_credentials"));

		// Verify email succeeds once.
		mockMvc.perform(post("/api/v1/auth/verify-email")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s"}
								""".formatted(rawToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.message").value("email_verified"));

		// Reusing the same token must fail.
		mockMvc.perform(post("/api/v1/auth/verify-email")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s"}
								""".formatted(rawToken)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("invalid_or_expired_token"));

		// Now login succeeds.
		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"newuser@example.com","password":"%s"}
								""".formatted(PASSWORD_1)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("CUSTOMER"))
				.andExpect(jsonPath("$.emailVerified").value(true));
	}

	@Test
	void registerRejectsRoleTamperingShortPasswordsAndMissingCsrf() throws Exception {
		String csrf = fetchCsrfToken();

		// Missing CSRF
		mockMvc.perform(post("/api/v1/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"attacker@example.com","password":"%s"}
								""".formatted(PASSWORD_1)))
				.andExpect(status().isForbidden());

		// Client attempts to set role
		mockMvc.perform(post("/api/v1/auth/register")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"attacker@example.com","password":"%s","role":"ADMIN"}
								""".formatted(PASSWORD_1)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("invalid_request"));

		// Password shorter than 12 characters
		mockMvc.perform(post("/api/v1/auth/register")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"short@example.com","password":"too-short"}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("validation_failed"));
	}

	@Test
	void duplicateRegisterDoesNotLeakOrOverwriteExistingVerifiedAccount() throws Exception {
		UserAccount existing = new UserAccount(
				"existing@example.com",
				passwordEncoder.encode(PASSWORD_1),
				Role.CUSTOMER,
				"Existing User",
				null,
				true);
		userAccountRepository.save(existing);
		String csrf = fetchCsrfToken();

		mockMvc.perform(post("/api/v1/auth/register")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"existing@example.com","password":"%s"}
								""".formatted(PASSWORD_2)))
				.andExpect(status().isAccepted());

		assertThat(emailSender.sent).isEmpty();
		UserAccount reloaded = userAccountRepository.findByEmailIgnoreCase("existing@example.com").orElseThrow();
		assertThat(passwordEncoder.matches(PASSWORD_1, reloaded.getPasswordHash())).isTrue();
	}

	@Test
	void resendVerificationInvalidatesPreviousTokenAndHidesUnknownEmails() throws Exception {
		String csrf = fetchCsrfToken();

		// Unknown email gets the exact same 202 without sending anything.
		mockMvc.perform(post("/api/v1/auth/resend-verification")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"nobody@example.com"}
								"""))
				.andExpect(status().isAccepted());
		assertThat(emailSender.sent).isEmpty();

		mockMvc.perform(post("/api/v1/auth/register")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"resend@example.com","password":"%s"}
								""".formatted(PASSWORD_1)))
				.andExpect(status().isAccepted());

		String firstToken = emailSender.sent.get(0).rawToken();

		mockMvc.perform(post("/api/v1/auth/resend-verification")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"resend@example.com"}
								"""))
				.andExpect(status().isAccepted());

		assertThat(emailSender.sent).hasSize(2);
		String secondToken = emailSender.sent.get(1).rawToken();

		// First token was invalidated when the second was issued.
		mockMvc.perform(post("/api/v1/auth/verify-email")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s"}
								""".formatted(firstToken)))
				.andExpect(status().isBadRequest());

		// Second token works.
		mockMvc.perform(post("/api/v1/auth/verify-email")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s"}
								""".formatted(secondToken)))
				.andExpect(status().isOk());
	}

	@Test
	void passwordResetUpdatesPasswordRevokesActiveSessionsAndRejectsTokenReuse() throws Exception {
		UserAccount user = userAccountRepository.save(new UserAccount(
				"resetme@example.com",
				passwordEncoder.encode(PASSWORD_1),
				Role.CUSTOMER,
				"Reset User",
				null,
				true));
		String csrf = fetchCsrfToken();

		// Log in to create an active session.
		MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"resetme@example.com","password":"%s"}
								""".formatted(PASSWORD_1)))
				.andExpect(status().isOk())
				.andReturn();
		MockHttpSession activeSession = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertThat(activeSession).isNotNull();

		mockMvc.perform(get("/api/v1/auth/me").session(activeSession))
				.andExpect(status().isOk());

		// Request reset (also verify unknown email returns same 202).
		mockMvc.perform(post("/api/v1/auth/forgot-password")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"unknown@example.com"}
								"""))
				.andExpect(status().isAccepted());
		assertThat(emailSender.sent).isEmpty();

		mockMvc.perform(post("/api/v1/auth/forgot-password")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"resetme@example.com"}
								"""))
				.andExpect(status().isAccepted());
		assertThat(emailSender.sent).hasSize(1);
		String resetToken = emailSender.sent.getFirst().rawToken();

		// Cannot use a PASSWORD_RESET token on verify-email.
		mockMvc.perform(post("/api/v1/auth/verify-email")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s"}
								""".formatted(resetToken)))
				.andExpect(status().isBadRequest());

		// Reset password succeeds.
		mockMvc.perform(post("/api/v1/auth/reset-password")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s","newPassword":"%s"}
								""".formatted(resetToken, PASSWORD_2)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.message").value("password_reset"));

		// Previously active session must now be rejected.
		mockMvc.perform(get("/api/v1/auth/me").session(activeSession))
				.andExpect(status().isUnauthorized());

		// Cannot reuse reset token.
		mockMvc.perform(post("/api/v1/auth/reset-password")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s","newPassword":"%s"}
								""".formatted(resetToken, PASSWORD_1)))
				.andExpect(status().isBadRequest());

		// Old password fails, new password works.
		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"resetme@example.com","password":"%s"}
								""".formatted(PASSWORD_1)))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"resetme@example.com","password":"%s"}
								""".formatted(PASSWORD_2)))
				.andExpect(status().isOk());

		assertThat(userAccountRepository.findById(user.getId()).orElseThrow().getSessionVersion()).isEqualTo(1L);
	}

	@Test
	void expiredTokenIsRejected() throws Exception {
		UserAccount user = userAccountRepository.save(new UserAccount(
				"expired@example.com",
				passwordEncoder.encode(PASSWORD_1),
				Role.CUSTOMER,
				"Expired",
				null,
				false));
		String rawExpiredToken = "expired-raw-token-value-123456";
		authTokenRepository.save(new AuthToken(
				user,
				AuthTokenType.EMAIL_VERIFICATION,
				sha256Hex(rawExpiredToken),
				Instant.now().minus(1, ChronoUnit.MINUTES)));

		String csrf = fetchCsrfToken();
		mockMvc.perform(post("/api/v1/auth/verify-email")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s"}
								""".formatted(rawExpiredToken)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("invalid_or_expired_token"));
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

	private static String sha256Hex(String value) throws Exception {
		MessageDigest digest = MessageDigest.getInstance("SHA-256");
		return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
	}
}
