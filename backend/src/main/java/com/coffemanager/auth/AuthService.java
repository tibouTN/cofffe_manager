package com.coffemanager.auth;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class AuthService {

	private final AuthenticationManager authenticationManager;
	private final SecurityContextRepository securityContextRepository;
	private final UserAccountRepository userAccountRepository;
	private final SecurityContextHolderStrategy securityContextHolderStrategy =
			SecurityContextHolder.getContextHolderStrategy();

	public AuthService(
			AuthenticationManager authenticationManager,
			SecurityContextRepository securityContextRepository,
			UserAccountRepository userAccountRepository) {
		this.authenticationManager = authenticationManager;
		this.securityContextRepository = securityContextRepository;
		this.userAccountRepository = userAccountRepository;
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
}
