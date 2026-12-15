package com.coffemanager.orders.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.common.PagedResponse;
import com.coffemanager.orders.dto.OrderResponse;
import com.coffemanager.orders.service.CustomerOrderService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/orders")
public class CustomerOrderController {

	private final CustomerOrderService customerOrderService;

	public CustomerOrderController(CustomerOrderService customerOrderService) {
		this.customerOrderService = customerOrderService;
	}

	@GetMapping("/my")
	public PagedResponse<OrderResponse> listMyOrders(
			@AuthenticationPrincipal AuthenticatedUser customer,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(PagedResponse.MAX_PAGE_SIZE) int size) {
		return customerOrderService.listMyOrders(customer.getId(), page, size);
	}

	@GetMapping("/{id}")
	public OrderResponse getMyOrder(
			@PathVariable Long id,
			@AuthenticationPrincipal AuthenticatedUser customer) {
		return customerOrderService.getMyOrder(id, customer.getId());
	}
}
