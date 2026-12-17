package com.coffemanager.reservations.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;

import com.coffemanager.reservations.domain.Reservation;
import com.coffemanager.reservations.domain.Table;
import com.coffemanager.reservations.exception.ReservationActionException;
import com.coffemanager.reservations.repository.ReservationTableRepository;
import com.coffemanager.reservations.repository.TableRepository;

final class ReservationRules {

	static final ZoneId SHOP_ZONE = ZoneId.of("Africa/Tunis");
	static final LocalTime OPENING_TIME = LocalTime.of(9, 0);
	static final LocalTime LATEST_START_TIME = LocalTime.of(21, 0);

	private ReservationRules() {
	}

	static void validateDateAndTime(LocalDate reservationDate, LocalTime startTime) {
		if (reservationDate.isBefore(LocalDate.now(SHOP_ZONE))) {
			throw new ReservationActionException(HttpStatus.BAD_REQUEST, "reservation_date_in_past");
		}
		if (reservationDate.getDayOfWeek() == DayOfWeek.MONDAY) {
			throw new ReservationActionException(HttpStatus.BAD_REQUEST, "shop_closed_on_monday");
		}
		if (startTime.isBefore(OPENING_TIME) || startTime.isAfter(LATEST_START_TIME)) {
			throw new ReservationActionException(HttpStatus.BAD_REQUEST, "invalid_reservation_time");
		}
	}

	static void autoAssignIfPossible(
			Reservation reservation,
			TableRepository tableRepository,
			ReservationTableRepository reservationTableRepository) {
		if (reservation.getPartySize() > 8) {
			return;
		}
		for (Table table : tableRepository.findByActiveTrueOrderBySeatsAscIdAsc()) {
			if (table.getSeats() < reservation.getPartySize()) {
				continue;
			}
			if (reservationTableRepository.countOverlapping(
					table.getId(),
					reservation.getReservationDate(),
					reservation.getStartTime(),
					reservation.getEndTime(),
					null) == 0) {
				reservation.addTable(table);
				return;
			}
		}
		throw new ReservationActionException(HttpStatus.CONFLICT, "no_available_table");
	}

	static void assignTables(
			Reservation reservation,
			List<Long> tableIds,
			TableRepository tableRepository,
			ReservationTableRepository reservationTableRepository) {
		if (tableIds == null || tableIds.isEmpty()) {
			throw new ReservationActionException(HttpStatus.BAD_REQUEST, "tables_required");
		}
		Set<Long> uniqueIds = new HashSet<>(tableIds);
		if (uniqueIds.size() != tableIds.size()) {
			throw new ReservationActionException(HttpStatus.BAD_REQUEST, "duplicate_table");
		}

		List<Table> tables = tableIds.stream()
				.map(id -> tableRepository.findByIdAndActiveTrue(id)
						.orElseThrow(() -> new ReservationActionException(
								HttpStatus.NOT_FOUND, "table_not_found")))
				.toList();

		int totalSeats = tables.stream().mapToInt(Table::getSeats).sum();
		if (totalSeats < reservation.getPartySize()) {
			throw new ReservationActionException(HttpStatus.BAD_REQUEST, "insufficient_table_capacity");
		}

		for (Table table : tables) {
			long overlapCount = reservationTableRepository.countOverlapping(
					table.getId(),
					reservation.getReservationDate(),
					reservation.getStartTime(),
					reservation.getEndTime(),
					reservation.getId());
			if (overlapCount > 0) {
				throw new ReservationActionException(HttpStatus.CONFLICT, "table_overlap");
			}
		}
		reservation.replaceTables(tables);
	}

	static void ensureAssignable(Reservation reservation) {
		int assignedSeats = reservation.getTables().stream()
				.filter(table -> !table.isCancelled())
				.mapToInt(table -> table.getTable().getSeats())
				.sum();
		if (assignedSeats < reservation.getPartySize()) {
			throw new ReservationActionException(HttpStatus.CONFLICT, "insufficient_table_capacity");
		}
	}
}
