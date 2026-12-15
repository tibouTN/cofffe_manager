package com.coffemanager.orders.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record OrderLineRequest(
		@NotNull Long menuItemId,
		@NotNull @Min(1) @Max(100) Integer quantity) {
}
