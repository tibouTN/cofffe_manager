package com.coffemanager.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyEmailRequest(
		@NotBlank @Size(min = 16, max = 256) String token) {
}
