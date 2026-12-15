package com.coffemanager.orders.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.common.PagedResponse;
import com.coffemanager.orders.domain.OrderStatus;
import com.coffemanager.orders.dto.CreateOrderRequest;
import com.coffemanager.orders.dto.OrderResponse;
import com.coffemanager.orders.dto.UpdateOrderStatusRequest;
import com.coffemanager.orders.service.StaffOrderService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/staff/orders")
public class StaffOrderController {

	private final StaffOrderService staffOrderService;

	public StaffOrderController(StaffOrderService staffOrderService) {
		this.staffOrderService = staffOrderService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public OrderResponse createOrder(
			@AuthenticationPrincipal AuthenticatedUser staff,
			@Valid @RequestBody CreateOrderRequest request) {
		return staffOrderService.createOrder(staff.getId(), request);
	}

	@GetMapping
	public PagedResponse<OrderResponse> listOrders(
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(PagedResponse.MAX_PAGE_SIZE) int size,
			@RequestParam(required = false) OrderStatus status) {
		return staffOrderService.listOrders(page, size, status);
	}

	@GetMapping("/{id}")
	public OrderResponse getOrder(@PathVariable Long id) {
		return staffOrderService.getOrder(id);
	}

	@PatchMapping("/{id}/status")
	public OrderResponse updateStatus(
			@PathVariable Long id,
			@Valid @RequestBody UpdateOrderStatusRequest request) {
		return staffOrderService.updateStatus(id, request);
	}

	@PatchMapping("/{id}/pay")
	public OrderResponse markPaid(@PathVariable Long id) {
		return staffOrderService.markPaid(id);
	}
}
