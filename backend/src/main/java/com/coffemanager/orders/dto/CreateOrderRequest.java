package com.coffemanager.orders.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(
		Long customerId,
		@NotEmpty @Size(max = 50) List<@Valid OrderLineRequest> items,
		@Size(max = 500) String notes) {
}
