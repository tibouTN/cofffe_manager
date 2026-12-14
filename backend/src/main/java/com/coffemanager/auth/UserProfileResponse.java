package com.coffemanager.auth;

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
