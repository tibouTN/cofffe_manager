package com.coffemanager.orders.dto;

import com.coffemanager.orders.domain.OrderStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateOrderStatusRequest(@NotNull OrderStatus status) {
}
