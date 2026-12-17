package com.coffemanager.reservations.dto;

import java.time.Instant;

import com.coffemanager.reservations.domain.Table;

public record TableResponse(
		Long id,
		int seats,
		boolean active,
		Instant createdAt,
		Instant updatedAt) {

	public static TableResponse from(Table table) {
		return new TableResponse(
				table.getId(),
				table.getSeats(),
				table.isActive(),
				table.getCreatedAt(),
				table.getUpdatedAt());
	}
}
