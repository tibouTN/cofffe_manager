package com.coffemanager.reservations.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.coffemanager.reservations.domain.Reservation;
import com.coffemanager.reservations.domain.ReservationStatus;

public record ReservationResponse(
		Long id,
		Long customerId,
		Long createdById,
		ReservationStatus status,
		int partySize,
		LocalDate reservationDate,
		LocalTime startTime,
		LocalTime endTime,
		String notes,
		List<ReservationTableResponse> tables,
		Instant createdAt,
		Instant updatedAt) {

	public static ReservationResponse from(Reservation reservation) {
		return new ReservationResponse(
				reservation.getId(),
				reservation.getCustomer() == null ? null : reservation.getCustomer().getId(),
				reservation.getCreatedBy().getId(),
				reservation.getStatus(),
				reservation.getPartySize(),
				reservation.getReservationDate(),
				reservation.getStartTime(),
				reservation.getEndTime(),
				reservation.getNotes(),
				reservation.getTables().stream()
						.filter(table -> !table.isCancelled())
						.map(ReservationTableResponse::from)
						.toList(),
				reservation.getCreatedAt(),
				reservation.getUpdatedAt());
	}
}
