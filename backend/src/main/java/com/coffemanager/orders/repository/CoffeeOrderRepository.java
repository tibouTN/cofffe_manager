package com.coffemanager.orders.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.coffemanager.orders.domain.CoffeeOrder;
import com.coffemanager.orders.domain.OrderStatus;

public interface CoffeeOrderRepository extends JpaRepository<CoffeeOrder, Long> {

	@Override
	@EntityGraph(attributePaths = {"customer", "createdBy"})
	Page<CoffeeOrder> findAll(Pageable pageable);

	@EntityGraph(attributePaths = {"customer", "createdBy"})
	Page<CoffeeOrder> findByStatus(OrderStatus status, Pageable pageable);

	@EntityGraph(attributePaths = {"items", "items.menuItem", "customer", "createdBy"})
	Optional<CoffeeOrder> findWithDetailsById(Long id);

	@EntityGraph(attributePaths = {"customer", "createdBy"})
	Page<CoffeeOrder> findByCustomerId(Long customerId, Pageable pageable);

	@EntityGraph(attributePaths = {"items", "items.menuItem", "customer", "createdBy"})
	Optional<CoffeeOrder> findByIdAndCustomerId(Long id, Long customerId);
}
