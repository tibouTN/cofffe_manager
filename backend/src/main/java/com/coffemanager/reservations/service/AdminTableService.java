package com.coffemanager.reservations.service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.coffemanager.common.PagedResponse;
import com.coffemanager.reservations.domain.Reservation;
import com.coffemanager.reservations.domain.ReservationStatus;
import com.coffemanager.reservations.domain.ReservationTable;
import com.coffemanager.reservations.domain.Table;
import com.coffemanager.reservations.dto.CreateTableRequest;
import com.coffemanager.reservations.dto.TableResponse;
import com.coffemanager.reservations.dto.UpdateTableSeatsRequest;
import com.coffemanager.reservations.exception.ReservationActionException;
import com.coffemanager.reservations.repository.ReservationRepository;
import com.coffemanager.reservations.repository.ReservationTableRepository;
import com.coffemanager.reservations.repository.TableRepository;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminTableService {

	private final TableRepository tableRepository;
	private final ReservationRepository reservationRepository;
	private final ReservationTableRepository reservationTableRepository;

	public AdminTableService(
			TableRepository tableRepository,
			ReservationRepository reservationRepository,
			ReservationTableRepository reservationTableRepository) {
		this.tableRepository = tableRepository;
		this.reservationRepository = reservationRepository;
		this.reservationTableRepository = reservationTableRepository;
	}

	@Transactional(readOnly = true)
	public PagedResponse<TableResponse> listTables(int page, int size) {
		validatePagination(page, size);
		Page<Table> tables = tableRepository.findAll(
				PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id")));
		return PagedResponse.from(tables.map(TableResponse::from));
	}

	@Transactional
	public TableResponse create(CreateTableRequest request) {
		return TableResponse.from(tableRepository.saveAndFlush(new Table(request.seats())));
	}

	@Transactional
	public TableResponse updateSeats(Long tableId, UpdateTableSeatsRequest request) {
		Table table = tableRepository.findById(tableId)
				.orElseThrow(() -> new ReservationActionException(HttpStatus.NOT_FOUND, "table_not_found"));
		if (!table.isActive()) {
			throw new ReservationActionException(HttpStatus.NOT_FOUND, "table_not_found");
		}
		if (table.getSeats() == request.seats()) {
			return TableResponse.from(table);
		}

		reassignAffectedReservations(table, request.seats());
		table.setSeats(request.seats());
		return TableResponse.from(tableRepository.saveAndFlush(table));
	}

	@Transactional
	public void remove(Long tableId) {
		Table table = tableRepository.findById(tableId)
				.orElseThrow(() -> new ReservationActionException(HttpStatus.NOT_FOUND, "table_not_found"));
		if (!table.isActive()) {
			throw new ReservationActionException(HttpStatus.NOT_FOUND, "table_not_found");
		}
		table.setActive(false);
	}

	private void reassignAffectedReservations(Table changedTable, int newSeats) {
		Map<Long, Reservation> affected = new HashMap<>();
		for (ReservationTable assignment : reservationTableRepository
				.findActiveAssignmentsByTableId(changedTable.getId())) {
			Reservation reservation = assignment.getReservation();
			if (reservation.getStatus() != ReservationStatus.CANCELLED
					&& !reservation.getReservationDate().isBefore(LocalDate.now(ReservationRules.SHOP_ZONE))) {
				affected.put(reservation.getId(), reservation);
			}
		}

		for (Reservation reservation : affected.values()) {
			List<Table> assignedTables = reservation.getTables().stream()
					.filter(table -> !table.isCancelled())
					.map(ReservationTable::getTable)
					.toList();
			int capacityAfterChange = assignedTables.stream()
					.mapToInt(table -> table.getId().equals(changedTable.getId())
							? newSeats
							: table.getSeats())
					.sum();
			if (capacityAfterChange >= reservation.getPartySize()) {
				continue;
			}

			Table replacement = findReplacement(changedTable, reservation, assignedTables, newSeats);
			List<Table> replacementTables = assignedTables.stream()
					.map(table -> table.getId().equals(changedTable.getId()) ? replacement : table)
					.toList();
			reservation.replaceTables(replacementTables);
			reservationRepository.saveAndFlush(reservation);
		}
	}

	private Table findReplacement(
			Table changedTable,
			Reservation reservation,
			List<Table> assignedTables,
			int newSeats) {
		List<Long> assignedIds = assignedTables.stream().map(Table::getId).toList();
		for (Table candidate : tableRepository.findByActiveTrueOrderBySeatsAscIdAsc()) {
			if (candidate.getId().equals(changedTable.getId()) || assignedIds.contains(candidate.getId())) {
				continue;
			}
			int capacity = assignedTables.stream()
					.mapToInt(table -> table.getId().equals(changedTable.getId())
							? candidate.getSeats()
							: table.getSeats())
					.sum();
			if (capacity < reservation.getPartySize()) {
				continue;
			}
			long overlapCount = reservationTableRepository.countOverlapping(
					candidate.getId(),
					reservation.getReservationDate(),
					reservation.getStartTime(),
					reservation.getEndTime(),
					reservation.getId());
			if (overlapCount == 0) {
				return candidate;
			}
		}
		throw new ReservationActionException(
				HttpStatus.CONFLICT, "no_suitable_reassignment_table");
	}

	private void validatePagination(int page, int size) {
		if (page < 0 || size < 1 || size > PagedResponse.MAX_PAGE_SIZE) {
			throw new ReservationActionException(HttpStatus.BAD_REQUEST, "invalid_pagination");
		}
	}
}
