package com.coffemanager.orders.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.common.PagedResponse;
import com.coffemanager.menu.domain.MenuItem;
import com.coffemanager.menu.repository.MenuItemRepository;
import com.coffemanager.orders.domain.CoffeeOrder;
import com.coffemanager.orders.domain.OrderItem;
import com.coffemanager.orders.domain.OrderStatus;
import com.coffemanager.orders.dto.CreateOrderRequest;
import com.coffemanager.orders.dto.OrderLineRequest;
import com.coffemanager.orders.dto.OrderResponse;
import com.coffemanager.orders.dto.UpdateOrderStatusRequest;
import com.coffemanager.orders.exception.OrderActionException;
import com.coffemanager.orders.repository.CoffeeOrderRepository;

@Service
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
public class StaffOrderService {

	static final BigDecimal TAX_RATE = new BigDecimal("0.07");
	private static final int MAX_QUANTITY_PER_ITEM = 100;

	private final CoffeeOrderRepository orderRepository;
	private final MenuItemRepository menuItemRepository;
	private final UserAccountRepository userAccountRepository;

	public StaffOrderService(
			CoffeeOrderRepository orderRepository,
			MenuItemRepository menuItemRepository,
			UserAccountRepository userAccountRepository) {
		this.orderRepository = orderRepository;
		this.menuItemRepository = menuItemRepository;
		this.userAccountRepository = userAccountRepository;
	}

	@Transactional
	public OrderResponse createOrder(Long staffUserId, CreateOrderRequest request) {
		Map<Long, Integer> quantitiesByItem = coalesceAndSortByItemId(request);
		Instant now = Instant.now();

		// Lock and decrement stock in ascending menuItemId order to prevent deadlocks and overselling.
		for (Map.Entry<Long, Integer> entry : quantitiesByItem.entrySet()) {
			Long menuItemId = entry.getKey();
			int qty = entry.getValue();
			int updated = menuItemRepository.decrementStockIfAvailable(menuItemId, qty, now);
			if (updated == 0) {
				MenuItem existing = menuItemRepository.findById(menuItemId)
						.orElseThrow(() -> new OrderActionException(HttpStatus.NOT_FOUND, "menu_item_not_found"));
				if (!existing.isAvailable()) {
					throw new OrderActionException(HttpStatus.CONFLICT, "menu_item_unavailable");
				}
				throw new OrderActionException(HttpStatus.CONFLICT, "insufficient_stock");
			}
		}

		UserAccount createdBy = userAccountRepository.findById(staffUserId)
				.orElseThrow(() -> new IllegalStateException("Authenticated staff user not found"));

		UserAccount customer = null;
		if (request.customerId() != null) {
			customer = userAccountRepository.findById(request.customerId())
					.filter(user -> user.isEnabled() && user.getRole() == Role.CUSTOMER)
					.orElseThrow(() -> new OrderActionException(HttpStatus.NOT_FOUND, "customer_not_found"));
		}

		Map<Long, MenuItem> menuItemsById = menuItemRepository.findAllById(quantitiesByItem.keySet()).stream()
				.collect(Collectors.toMap(MenuItem::getId, Function.identity()));

		BigDecimal subtotal = BigDecimal.ZERO.setScale(3, RoundingMode.UNNECESSARY);
		java.util.List<OrderItem> lines = new java.util.ArrayList<>(quantitiesByItem.size());
		for (Map.Entry<Long, Integer> entry : quantitiesByItem.entrySet()) {
			OrderItem line = new OrderItem(menuItemsById.get(entry.getKey()), entry.getValue());
			subtotal = subtotal.add(line.getLineTotalTnd());
			lines.add(line);
		}

		BigDecimal tax = subtotal.multiply(TAX_RATE).setScale(3, RoundingMode.HALF_UP);
		CoffeeOrder order = new CoffeeOrder(customer, createdBy, subtotal, tax, request.notes());
		lines.forEach(order::addItem);

		return OrderResponse.from(orderRepository.saveAndFlush(order));
	}

	@Transactional(readOnly = true)
	public PagedResponse<OrderResponse> listOrders(int page, int size, OrderStatus status) {
		Pageable pageable = createPageable(page, size, Sort.by(Sort.Direction.DESC, "id"));
		Page<CoffeeOrder> orders = status == null
				? orderRepository.findAll(pageable)
				: orderRepository.findByStatus(status, pageable);
		return PagedResponse.from(orders.map(OrderResponse::from));
	}

	@Transactional(readOnly = true)
	public OrderResponse getOrder(Long orderId) {
		CoffeeOrder order = orderRepository.findWithDetailsById(orderId)
				.orElseThrow(() -> new OrderActionException(HttpStatus.NOT_FOUND, "order_not_found"));
		return OrderResponse.from(order);
	}

	@Transactional
	public OrderResponse updateStatus(Long orderId, UpdateOrderStatusRequest request) {
		CoffeeOrder order = orderRepository.findWithDetailsById(orderId)
				.orElseThrow(() -> new OrderActionException(HttpStatus.NOT_FOUND, "order_not_found"));
		OrderStatus next = request.status();
		if (!order.getStatus().canTransitionTo(next)) {
			throw new OrderActionException(HttpStatus.CONFLICT, "invalid_status_transition");
		}
		order.setStatus(next);

		if (next == OrderStatus.CANCELLED) {
			Instant now = Instant.now();
			order.getItems().stream()
					.sorted(Comparator.comparing(item -> item.getMenuItem().getId()))
					.forEach(item -> menuItemRepository.restoreStock(
							item.getMenuItem().getId(), item.getQuantity(), now));
		}

		// Reload details after any flush/clear so response stays complete.
		return OrderResponse.from(orderRepository.findWithDetailsById(orderId).orElse(order));
	}

	@Transactional
	public OrderResponse markPaid(Long orderId) {
		CoffeeOrder order = orderRepository.findWithDetailsById(orderId)
				.orElseThrow(() -> new OrderActionException(HttpStatus.NOT_FOUND, "order_not_found"));
		if (order.getStatus() == OrderStatus.CANCELLED) {
			throw new OrderActionException(HttpStatus.CONFLICT, "cannot_pay_cancelled_order");
		}
		if (order.isPaid()) {
			throw new OrderActionException(HttpStatus.CONFLICT, "order_already_paid");
		}
		order.markPaid(Instant.now());
		return OrderResponse.from(orderRepository.saveAndFlush(order));
	}

	static Pageable createPageable(int page, int size, Sort sort) {
		if (page < 0 || size < 1 || size > PagedResponse.MAX_PAGE_SIZE) {
			throw new OrderActionException(HttpStatus.BAD_REQUEST, "invalid_pagination");
		}
		return PageRequest.of(page, size, sort);
	}

	private static Map<Long, Integer> coalesceAndSortByItemId(CreateOrderRequest request) {
		Map<Long, Integer> quantities = new TreeMap<>();
		for (OrderLineRequest line : request.items()) {
			int merged = quantities.getOrDefault(line.menuItemId(), 0) + line.quantity();
			if (merged > MAX_QUANTITY_PER_ITEM) {
				throw new OrderActionException(HttpStatus.BAD_REQUEST, "invalid_item_quantity");
			}
			quantities.put(line.menuItemId(), merged);
		}
		return quantities;
	}
}
