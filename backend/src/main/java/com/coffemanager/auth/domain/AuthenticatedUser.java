package com.coffemanager.auth.domain;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class AuthenticatedUser implements UserDetails {

	private final Long id;
	private final String email;
	private final String passwordHash;
	private final Role role;
	private final boolean enabled;
	private final long sessionVersion;

	public AuthenticatedUser(UserAccount account) {
		this.id = account.getId();
		this.email = account.getEmail();
		this.passwordHash = account.getPasswordHash();
		this.role = account.getRole();
		// Unverified users are treated as disabled until email verification completes.
		this.enabled = account.isEnabled() && account.isEmailVerified();
		this.sessionVersion = account.getSessionVersion();
	}

	public Long getId() {
		return id;
	}

	public Role getRole() {
		return role;
	}

	public long getSessionVersion() {
		return sessionVersion;
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
	}

	@Override
	public String getPassword() {
		return passwordHash;
	}

	@Override
	public String getUsername() {
		return email;
	}

	@Override
	public boolean isEnabled() {
		return enabled;
	}
}
