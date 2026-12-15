package com.coffemanager.auth.dto;

import java.time.Instant;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;

public record AdminUserResponse(
		Long id,
		String email,
		Role role,
		String fullName,
		String phone,
		boolean emailVerified,
		boolean enabled,
		Instant createdAt) {

	public static AdminUserResponse from(UserAccount account) {
		return new AdminUserResponse(
				account.getId(),
				account.getEmail(),
				account.getRole(),
				account.getFullName(),
				account.getPhone(),
				account.isEmailVerified(),
				account.isEnabled(),
				account.getCreatedAt());
	}
}
