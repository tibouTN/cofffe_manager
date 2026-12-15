package com.coffemanager.orders.dto;

import java.math.BigDecimal;

import com.coffemanager.orders.domain.OrderItem;

public record OrderItemResponse(
		Long menuItemId,
		String itemName,
		BigDecimal unitPriceTnd,
		int quantity,
		BigDecimal lineTotalTnd) {

	public static OrderItemResponse from(OrderItem item) {
		return new OrderItemResponse(
				item.getMenuItem().getId(),
				item.getItemName(),
				item.getUnitPriceTnd(),
				item.getQuantity(),
				item.getLineTotalTnd());
	}
}
