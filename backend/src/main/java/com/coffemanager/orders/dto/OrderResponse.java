package com.coffemanager.orders.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.coffemanager.orders.domain.CoffeeOrder;
import com.coffemanager.orders.domain.OrderStatus;

public record OrderResponse(
		Long id,
		Long customerId,
		Long createdById,
		OrderStatus status,
		boolean paid,
		Instant paidAt,
		BigDecimal subtotalTnd,
		BigDecimal taxTnd,
		BigDecimal totalTnd,
		String notes,
		List<OrderItemResponse> items,
		Instant createdAt,
		Instant updatedAt) {

	public static OrderResponse from(CoffeeOrder order) {
		return new OrderResponse(
				order.getId(),
				order.getCustomer() == null ? null : order.getCustomer().getId(),
				order.getCreatedBy().getId(),
				order.getStatus(),
				order.isPaid(),
				order.getPaidAt(),
				order.getSubtotalTnd(),
				order.getTaxTnd(),
				order.getTotalTnd(),
				order.getNotes(),
				order.getItems().stream().map(OrderItemResponse::from).toList(),
				order.getCreatedAt(),
				order.getUpdatedAt());
	}
}
