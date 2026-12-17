package com.coffemanager.reservations.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.common.PagedResponse;
import com.coffemanager.reservations.dto.CreateReservationRequest;
import com.coffemanager.reservations.dto.ReservationResponse;
import com.coffemanager.reservations.service.CustomerReservationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/reservations")
public class CustomerReservationController {

	private final CustomerReservationService customerReservationService;

	public CustomerReservationController(CustomerReservationService customerReservationService) {
		this.customerReservationService = customerReservationService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ReservationResponse create(
			@AuthenticationPrincipal AuthenticatedUser customer,
			@Valid @RequestBody CreateReservationRequest request) {
		return customerReservationService.create(customer.getId(), request);
	}

	@GetMapping("/my")
	public PagedResponse<ReservationResponse> listMy(
			@AuthenticationPrincipal AuthenticatedUser customer,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(PagedResponse.MAX_PAGE_SIZE) int size) {
		return customerReservationService.listMyReservations(customer.getId(), page, size);
	}

	@GetMapping("/{id}")
	public ReservationResponse get(
			@PathVariable Long id,
			@AuthenticationPrincipal AuthenticatedUser customer) {
		return customerReservationService.getMyReservation(id, customer.getId());
	}

	@DeleteMapping("/{id}")
	public ReservationResponse cancel(
			@PathVariable Long id,
			@AuthenticationPrincipal AuthenticatedUser customer) {
		return customerReservationService.cancel(id, customer.getId());
	}
}
