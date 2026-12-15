package com.coffemanager.menu.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.coffemanager.menu.domain.MenuCategory;
import com.coffemanager.menu.domain.MenuItem;

public record AdminMenuItemResponse(
		Long id,
		String name,
		String description,
		MenuCategory category,
		BigDecimal priceTnd,
		int stockQuantity,
		boolean available,
		Instant createdAt,
		Instant updatedAt) {

	public static AdminMenuItemResponse from(MenuItem item) {
		return new AdminMenuItemResponse(
				item.getId(),
				item.getName(),
				item.getDescription(),
				item.getCategory(),
				item.getPriceTnd(),
				item.getStockQuantity(),
				item.isAvailable(),
				item.getCreatedAt(),
				item.getUpdatedAt());
	}
}
