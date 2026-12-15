package com.coffemanager.auth.dto;

import com.coffemanager.auth.domain.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateStaffUserRequest(
		@NotBlank @Email @Size(max = 254) String email,
		@NotBlank @Size(min = 12, max = 128) String password,
		@NotNull Role role,
		@Size(max = 120) String fullName,
		@Size(max = 30) String phone) {
}
