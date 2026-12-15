package com.coffemanager.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
		@NotBlank @Size(min = 16, max = 256) String token,
		@NotBlank @Size(min = 12, max = 128) String newPassword) {
}
