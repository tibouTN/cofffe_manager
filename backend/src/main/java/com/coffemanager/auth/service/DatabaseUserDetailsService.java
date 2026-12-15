package com.coffemanager.auth.service;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.repository.UserAccountRepository;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {

	private final UserAccountRepository userAccountRepository;

	public DatabaseUserDetailsService(UserAccountRepository userAccountRepository) {
		this.userAccountRepository = userAccountRepository;
	}

	@Override
	public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
		String normalized = UserAccount.normalizeEmail(username);
		if (normalized == null || normalized.isBlank()) {
			throw new UsernameNotFoundException("Invalid credentials");
		}
		return userAccountRepository.findByEmailIgnoreCase(normalized)
				.map(AuthenticatedUser::new)
				.orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
	}
}
