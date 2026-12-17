package com.coffemanager.reservations.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AssignTablesRequest(
		@NotEmpty @Size(max = 20) List<@Valid @NotNull Long> tableIds) {
}
