package com.coffemanager.menu.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateMenuStockRequest(
		@NotNull @Min(0) @Max(100_000) Integer stockQuantity) {
}
