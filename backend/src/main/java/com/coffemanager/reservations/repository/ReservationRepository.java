package com.coffemanager.reservations.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.coffemanager.reservations.domain.Reservation;
import com.coffemanager.reservations.domain.ReservationStatus;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

	@Override
	@EntityGraph(attributePaths = {"customer", "createdBy", "tables", "tables.table"})
	Page<Reservation> findAll(Pageable pageable);

	@EntityGraph(attributePaths = {"customer", "createdBy", "tables", "tables.table"})
	Page<Reservation> findByStatus(ReservationStatus status, Pageable pageable);

	@EntityGraph(attributePaths = {"customer", "createdBy", "tables", "tables.table"})
	Page<Reservation> findByCustomerId(Long customerId, Pageable pageable);

	@EntityGraph(attributePaths = {"customer", "createdBy", "tables", "tables.table"})
	Optional<Reservation> findWithDetailsById(Long id);

	@EntityGraph(attributePaths = {"customer", "createdBy", "tables", "tables.table"})
	Optional<Reservation> findByIdAndCustomerId(Long id, Long customerId);
}
