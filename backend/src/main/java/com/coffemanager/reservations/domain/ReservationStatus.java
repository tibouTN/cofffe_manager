package com.coffemanager.reservations.domain;

public enum ReservationStatus {
	PENDING,
	CONFIRMED,
	CANCELLED;

	public boolean canTransitionTo(ReservationStatus next) {
		return switch (this) {
			case PENDING -> next == CONFIRMED || next == CANCELLED;
			case CONFIRMED -> next == CANCELLED;
			case CANCELLED -> false;
		};
	}
}
