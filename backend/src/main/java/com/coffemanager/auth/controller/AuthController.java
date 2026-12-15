package com.coffemanager.auth.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.auth.dto.EmailOnlyRequest;
import com.coffemanager.auth.dto.LoginRequest;
import com.coffemanager.auth.dto.RegisterRequest;
import com.coffemanager.auth.dto.ResetPasswordRequest;
import com.coffemanager.auth.dto.UserProfileResponse;
import com.coffemanager.auth.dto.VerifyEmailRequest;
import com.coffemanager.auth.service.AuthService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService authService;
	private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	/** Lets the SPA obtain an XSRF-TOKEN cookie before making its first POST request. */
	@GetMapping("/csrf")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void csrf() {
		// csrf.spa() attaches the XSRF-TOKEN cookie to the response automatically.
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public Map<String, String> register(@Valid @RequestBody RegisterRequest request) {
		authService.register(request);
		return Map.of("message", "If the email can be registered, a verification email has been sent.");
	}

	@PostMapping("/verify-email")
	public Map<String, String> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
		authService.verifyEmail(request);
		return Map.of("message", "email_verified");
	}

	@PostMapping("/resend-verification")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public Map<String, String> resendVerification(@Valid @RequestBody EmailOnlyRequest request) {
		authService.resendVerification(request);
		return Map.of("message", "If the account exists and needs verification, an email has been sent.");
	}

	@PostMapping("/forgot-password")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public Map<String, String> forgotPassword(@Valid @RequestBody EmailOnlyRequest request) {
		authService.forgotPassword(request);
		return Map.of("message", "If the account exists, a password reset email has been sent.");
	}

	@PostMapping("/reset-password")
	public Map<String, String> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
		authService.resetPassword(request);
		return Map.of("message", "password_reset");
	}

	@PostMapping("/login")
	public ResponseEntity<?> login(
			@Valid @RequestBody LoginRequest request,
			HttpServletRequest servletRequest,
			HttpServletResponse servletResponse) {
		try {
			UserProfileResponse profile = authService.login(request, servletRequest, servletResponse);
			return ResponseEntity.ok(profile);
		} catch (AuthenticationException ex) {
			// Generic message: never reveal whether the email exists or is unverified.
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
					.body(Map.of("error", "invalid_credentials"));
		}
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(
			HttpServletRequest request,
			HttpServletResponse response,
			Authentication authentication) {
		logoutHandler.logout(request, response, authentication);
	}

	@GetMapping("/me")
	public UserProfileResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
		return authService.getProfileById(user.getId());
	}
}
