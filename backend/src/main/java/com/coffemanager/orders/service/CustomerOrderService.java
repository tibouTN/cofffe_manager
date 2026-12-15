package com.coffemanager.orders.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.coffemanager.common.PagedResponse;
import com.coffemanager.orders.domain.CoffeeOrder;
import com.coffemanager.orders.dto.OrderResponse;
import com.coffemanager.orders.exception.OrderActionException;
import com.coffemanager.orders.repository.CoffeeOrderRepository;

@Service
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerOrderService {

	private final CoffeeOrderRepository orderRepository;

	public CustomerOrderService(CoffeeOrderRepository orderRepository) {
		this.orderRepository = orderRepository;
	}

	@Transactional(readOnly = true)
	public PagedResponse<OrderResponse> listMyOrders(Long customerId, int page, int size) {
		Pageable pageable = StaffOrderService.createPageable(page, size, Sort.by(Sort.Direction.DESC, "id"));
		Page<CoffeeOrder> orders = orderRepository.findByCustomerId(customerId, pageable);
		return PagedResponse.from(orders.map(OrderResponse::from));
	}

	@Transactional(readOnly = true)
	public OrderResponse getMyOrder(Long orderId, Long customerId) {
		// Always filter by id AND customerId so a customer cannot read another customer's order (IDOR).
		CoffeeOrder order = orderRepository.findByIdAndCustomerId(orderId, customerId)
				.orElseThrow(() -> new OrderActionException(HttpStatus.NOT_FOUND, "order_not_found"));
		return OrderResponse.from(order);
	}
}
