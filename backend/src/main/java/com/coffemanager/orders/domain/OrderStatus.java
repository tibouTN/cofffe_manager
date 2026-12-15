package com.coffemanager.orders.domain;

public enum OrderStatus {
	PENDING,
	PREPARING,
	READY,
	COMPLETED,
	CANCELLED;

	public boolean canTransitionTo(OrderStatus next) {
		return switch (this) {
			case PENDING -> next == PREPARING || next == READY || next == CANCELLED;
			case PREPARING -> next == READY || next == COMPLETED || next == CANCELLED;
			case READY -> next == COMPLETED || next == CANCELLED;
			case COMPLETED, CANCELLED -> false;
		};
	}
}
