package com.coffemanager.reservations.dto;

import com.coffemanager.reservations.domain.ReservationTable;

public record ReservationTableResponse(
		Long tableId,
		int seats) {

	public static ReservationTableResponse from(ReservationTable assignment) {
		return new ReservationTableResponse(
				assignment.getTable().getId(),
				assignment.getTable().getSeats());
	}
}
