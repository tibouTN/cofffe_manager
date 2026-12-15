package com.coffemanager.menu.dto;

import java.math.BigDecimal;

import com.coffemanager.menu.domain.MenuCategory;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpsertMenuItemRequest(
		@NotBlank @Size(max = 120) String name,
		@Size(max = 500) String description,
		@NotNull MenuCategory category,
		@NotNull @DecimalMin("0.001") @Digits(integer = 9, fraction = 3) BigDecimal priceTnd,
		@NotNull @Min(0) @Max(100_000) Integer stockQuantity,
		@NotNull Boolean available) {
}
