package com.coffemanager.reservations.repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.coffemanager.reservations.domain.ReservationTable;

public interface ReservationTableRepository extends JpaRepository<ReservationTable, Long> {

	@Query("""
			SELECT COUNT(rt)
			  FROM ReservationTable rt
			 WHERE rt.table.id = :tableId
			   AND rt.cancelled = false
			   AND rt.reservationDate = :reservationDate
			   AND rt.startTime < :endTime
			   AND rt.endTime > :startTime
			   AND (:excludeReservationId IS NULL OR rt.reservation.id <> :excludeReservationId)
			""")
	long countOverlapping(
			@Param("tableId") Long tableId,
			@Param("reservationDate") LocalDate reservationDate,
			@Param("startTime") LocalTime startTime,
			@Param("endTime") LocalTime endTime,
			@Param("excludeReservationId") Long excludeReservationId);

	@Query("""
			SELECT rt
			  FROM ReservationTable rt
			  JOIN FETCH rt.reservation r
			  JOIN FETCH rt.table t
			 WHERE rt.table.id = :tableId
			   AND rt.cancelled = false
			   AND r.status <> com.coffemanager.reservations.domain.ReservationStatus.CANCELLED
			""")
	List<ReservationTable> findActiveAssignmentsByTableId(@Param("tableId") Long tableId);
}
