package com.coffemanager.reservations.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateTableSeatsRequest(
		@NotNull @Min(1) @Max(8) Integer seats) {
}
