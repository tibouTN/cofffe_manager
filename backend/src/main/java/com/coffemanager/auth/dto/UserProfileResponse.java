package com.coffemanager.auth.dto;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;

public record UserProfileResponse(
		Long id,
		String email,
		Role role,
		String fullName,
		String phone,
		boolean emailVerified) {

	public static UserProfileResponse from(UserAccount account) {
		return new UserProfileResponse(
				account.getId(),
				account.getEmail(),
				account.getRole(),
				account.getFullName(),
				account.getPhone(),
				account.isEmailVerified());
	}
}
