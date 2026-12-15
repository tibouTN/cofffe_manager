package com.coffemanager.auth.filter;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.auth.repository.UserAccountRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Ensures an active HTTP session still matches an enabled, verified account with the same
 * sessionVersion (so password resets or account disables take effect immediately).
 */
public class SessionValidationFilter extends OncePerRequestFilter {

	private final UserAccountRepository userAccountRepository;

	public SessionValidationFilter(UserAccountRepository userAccountRepository) {
		this.userAccountRepository = userAccountRepository;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser principal) {
			boolean stillValid = userAccountRepository.findById(principal.getId())
					.map(account -> account.isEnabled()
							&& account.isEmailVerified()
							&& account.getSessionVersion() == principal.getSessionVersion())
					.orElse(false);
			if (!stillValid) {
				SecurityContextHolder.clearContext();
				HttpSession session = request.getSession(false);
				if (session != null) {
					session.invalidate();
				}
			}
		}
		filterChain.doFilter(request, response);
	}
}
