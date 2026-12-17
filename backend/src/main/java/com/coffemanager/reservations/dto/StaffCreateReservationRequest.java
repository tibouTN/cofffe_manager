package com.coffemanager.reservations.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StaffCreateReservationRequest(
		Long customerId,
		@NotNull @Min(1) @Max(20) Integer partySize,
		@NotNull LocalDate reservationDate,
		@NotNull LocalTime startTime,
		@Size(max = 500) String notes,
		@Size(max = 20) List<@Valid @NotNull Long> tableIds) {
}
