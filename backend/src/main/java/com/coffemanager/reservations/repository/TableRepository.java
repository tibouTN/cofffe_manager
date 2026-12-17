package com.coffemanager.reservations.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.coffemanager.reservations.domain.Table;

public interface TableRepository extends JpaRepository<Table, Long> {

	Page<Table> findByActiveTrue(Pageable pageable);

	List<Table> findByActiveTrueOrderBySeatsAscIdAsc();

	Optional<Table> findByIdAndActiveTrue(Long id);
}
