package com.coffemanager.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.coffemanager.auth.domain.AuthToken;
import com.coffemanager.auth.domain.AuthTokenType;
import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.dto.EmailOnlyRequest;
import com.coffemanager.auth.dto.LoginRequest;
import com.coffemanager.auth.dto.RegisterRequest;
import com.coffemanager.auth.dto.ResetPasswordRequest;
import com.coffemanager.auth.dto.UserProfileResponse;
import com.coffemanager.auth.dto.VerifyEmailRequest;
import com.coffemanager.auth.exception.InvalidTokenException;
import com.coffemanager.auth.mail.AuthEmailSender;
import com.coffemanager.auth.repository.AuthTokenRepository;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.common.TextNormalizer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class AuthService {

	static final Duration VERIFICATION_TOKEN_TTL = Duration.ofHours(24);
	static final Duration PASSWORD_RESET_TOKEN_TTL = Duration.ofMinutes(30);
	private static final int TOKEN_BYTE_LENGTH = 32;

	private final AuthenticationManager authenticationManager;
	private final SecurityContextRepository securityContextRepository;
	private final UserAccountRepository userAccountRepository;
	private final AuthTokenRepository authTokenRepository;
	private final PasswordEncoder passwordEncoder;
	private final AuthEmailSender authEmailSender;
	private final SecureRandom secureRandom = new SecureRandom();
	private final SecurityContextHolderStrategy securityContextHolderStrategy =
			SecurityContextHolder.getContextHolderStrategy();

	public AuthService(
			AuthenticationManager authenticationManager,
			SecurityContextRepository securityContextRepository,
			UserAccountRepository userAccountRepository,
			AuthTokenRepository authTokenRepository,
			PasswordEncoder passwordEncoder,
			AuthEmailSender authEmailSender) {
		this.authenticationManager = authenticationManager;
		this.securityContextRepository = securityContextRepository;
		this.userAccountRepository = userAccountRepository;
		this.authTokenRepository = authTokenRepository;
		this.passwordEncoder = passwordEncoder;
		this.authEmailSender = authEmailSender;
	}

	@Transactional(readOnly = true)
	public UserProfileResponse login(
			LoginRequest request,
			HttpServletRequest servletRequest,
			HttpServletResponse servletResponse) {
		String normalizedEmail = UserAccount.normalizeEmail(request.email());
		UsernamePasswordAuthenticationToken token =
				UsernamePasswordAuthenticationToken.unauthenticated(normalizedEmail, request.password());
		Authentication authentication = authenticationManager.authenticate(token);

		// Create a session if needed and rotate its ID to prevent session fixation attacks.
		servletRequest.getSession(true);
		servletRequest.changeSessionId();

		SecurityContext context = securityContextHolderStrategy.createEmptyContext();
		context.setAuthentication(authentication);
		securityContextHolderStrategy.setContext(context);
		securityContextRepository.saveContext(context, servletRequest, servletResponse);

		AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
		return getProfileById(principal.getId());
	}

	@Transactional(readOnly = true)
	public UserProfileResponse getProfileById(Long userId) {
		UserAccount account = userAccountRepository.findById(userId)
				.orElseThrow(() -> new IllegalStateException("Authenticated user not found"));
		return UserProfileResponse.from(account);
	}

	@Transactional
	public void register(RegisterRequest request) {
		String normalizedEmail = UserAccount.normalizeEmail(request.email());
		Optional<UserAccount> existing = userAccountRepository.findByEmailIgnoreCase(normalizedEmail);
		if (existing.isPresent()) {
			UserAccount account = existing.get();
			// Hash anyway, so this path costs the same time as creating a new account.
			// Otherwise response time would reveal which emails are registered.
			passwordEncoder.encode(request.password());
			// Do not overwrite password or leak whether the email exists.
			if (account.isEnabled() && !account.isEmailVerified()) {
				issueAndSendVerification(account);
			}
			return;
		}

		UserAccount newCustomer = new UserAccount(
				normalizedEmail,
				passwordEncoder.encode(request.password()),
				Role.CUSTOMER,
				TextNormalizer.trimToNull(request.fullName()),
				TextNormalizer.trimToNull(request.phone()),
				false);
		userAccountRepository.save(newCustomer);
		issueAndSendVerification(newCustomer);
	}

	@Transactional
	public void verifyEmail(VerifyEmailRequest request) {
		Instant now = Instant.now();
		AuthToken token = findUsableToken(request.token(), AuthTokenType.EMAIL_VERIFICATION, now);
		UserAccount account = token.getUser();
		if (!account.isEnabled()) {
			throw new InvalidTokenException();
		}
		account.setEmailVerified(true);
		token.markUsed(now);
	}

	@Transactional
	public void resendVerification(EmailOnlyRequest request) {
		String normalizedEmail = UserAccount.normalizeEmail(request.email());
		userAccountRepository.findByEmailIgnoreCase(normalizedEmail)
				.filter(account -> account.isEnabled() && !account.isEmailVerified())
				.ifPresent(this::issueAndSendVerification);
	}

	@Transactional
	public void forgotPassword(EmailOnlyRequest request) {
		String normalizedEmail = UserAccount.normalizeEmail(request.email());
		userAccountRepository.findByEmailIgnoreCase(normalizedEmail)
				.filter(account -> account.isEnabled() && account.isEmailVerified())
				.ifPresent(this::issueAndSendPasswordReset);
	}

	@Transactional
	public void resetPassword(ResetPasswordRequest request) {
		Instant now = Instant.now();
		AuthToken token = findUsableToken(request.token(), AuthTokenType.PASSWORD_RESET, now);
		UserAccount account = token.getUser();
		if (!account.isEnabled()) {
			throw new InvalidTokenException();
		}
		account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
		account.incrementSessionVersion();
		token.markUsed(now);
	}

	private void issueAndSendVerification(UserAccount account) {
		String rawToken = issueToken(account, AuthTokenType.EMAIL_VERIFICATION, VERIFICATION_TOKEN_TTL);
		authEmailSender.sendVerificationEmail(account.getEmail(), rawToken);
	}

	private void issueAndSendPasswordReset(UserAccount account) {
		String rawToken = issueToken(account, AuthTokenType.PASSWORD_RESET, PASSWORD_RESET_TOKEN_TTL);
		authEmailSender.sendPasswordResetEmail(account.getEmail(), rawToken);
	}

	private String issueToken(UserAccount account, AuthTokenType tokenType, Duration ttl) {
		Instant now = Instant.now();
		authTokenRepository.invalidateUnusedTokens(account.getId(), tokenType, now);

		byte[] randomBytes = new byte[TOKEN_BYTE_LENGTH];
		secureRandom.nextBytes(randomBytes);
		String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

		AuthToken authToken = new AuthToken(account, tokenType, sha256Hex(rawToken), now.plus(ttl));
		authTokenRepository.save(authToken);
		return rawToken;
	}

	private AuthToken findUsableToken(String rawToken, AuthTokenType expectedType, Instant now) {
		AuthToken token = authTokenRepository.findByTokenHashAndTokenType(sha256Hex(rawToken), expectedType)
				.orElseThrow(InvalidTokenException::new);
		if (!token.isUsableAt(now)) {
			throw new InvalidTokenException();
		}
		return token;
	}

	static String sha256Hex(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
		}
	}
}
