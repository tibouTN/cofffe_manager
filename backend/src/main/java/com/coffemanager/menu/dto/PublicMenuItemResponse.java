package com.coffemanager.menu.dto;

import java.math.BigDecimal;

import com.coffemanager.menu.domain.MenuCategory;
import com.coffemanager.menu.domain.MenuItem;

public record PublicMenuItemResponse(
		Long id,
		String name,
		String description,
		MenuCategory category,
		BigDecimal priceTnd,
		boolean inStock) {

	public static PublicMenuItemResponse from(MenuItem item) {
		return new PublicMenuItemResponse(
				item.getId(),
				item.getName(),
				item.getDescription(),
				item.getCategory(),
				item.getPriceTnd(),
				item.getStockQuantity() > 0);
	}
}
