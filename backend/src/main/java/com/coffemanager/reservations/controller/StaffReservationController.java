package com.coffemanager.reservations.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.common.PagedResponse;
import com.coffemanager.reservations.domain.ReservationStatus;
import com.coffemanager.reservations.dto.AssignTablesRequest;
import com.coffemanager.reservations.dto.ReservationResponse;
import com.coffemanager.reservations.dto.StaffCreateReservationRequest;
import com.coffemanager.reservations.service.StaffReservationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/staff/reservations")
public class StaffReservationController {

	private final StaffReservationService staffReservationService;

	public StaffReservationController(StaffReservationService staffReservationService) {
		this.staffReservationService = staffReservationService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ReservationResponse create(
			@AuthenticationPrincipal AuthenticatedUser staff,
			@Valid @RequestBody StaffCreateReservationRequest request) {
		return staffReservationService.create(staff.getId(), request);
	}

	@GetMapping
	public PagedResponse<ReservationResponse> list(
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(PagedResponse.MAX_PAGE_SIZE) int size,
			@RequestParam(required = false) ReservationStatus status) {
		return staffReservationService.listReservations(page, size, status);
	}

	@GetMapping("/{id}")
	public ReservationResponse get(@PathVariable Long id) {
		return staffReservationService.getReservation(id);
	}

	@PutMapping("/{id}/tables")
	public ReservationResponse assignTables(
			@PathVariable Long id,
			@Valid @RequestBody AssignTablesRequest request) {
		return staffReservationService.assignTables(id, request);
	}

	@PatchMapping("/{id}/confirm")
	public ReservationResponse confirm(@PathVariable Long id) {
		return staffReservationService.confirm(id);
	}

	@DeleteMapping("/{id}")
	public ReservationResponse cancel(@PathVariable Long id) {
		return staffReservationService.cancel(id);
	}
}
