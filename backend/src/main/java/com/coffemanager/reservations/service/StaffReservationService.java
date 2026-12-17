package com.coffemanager.reservations.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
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
import com.coffemanager.reservations.domain.Reservation;
import com.coffemanager.reservations.domain.ReservationStatus;
import com.coffemanager.reservations.dto.AssignTablesRequest;
import com.coffemanager.reservations.dto.ReservationResponse;
import com.coffemanager.reservations.dto.StaffCreateReservationRequest;
import com.coffemanager.reservations.exception.ReservationActionException;
import com.coffemanager.reservations.repository.ReservationRepository;
import com.coffemanager.reservations.repository.ReservationTableRepository;
import com.coffemanager.reservations.repository.TableRepository;

@Service
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
public class StaffReservationService {

	private final ReservationRepository reservationRepository;
	private final ReservationTableRepository reservationTableRepository;
	private final TableRepository tableRepository;
	private final UserAccountRepository userAccountRepository;

	public StaffReservationService(
			ReservationRepository reservationRepository,
			ReservationTableRepository reservationTableRepository,
			TableRepository tableRepository,
			UserAccountRepository userAccountRepository) {
		this.reservationRepository = reservationRepository;
		this.reservationTableRepository = reservationTableRepository;
		this.tableRepository = tableRepository;
		this.userAccountRepository = userAccountRepository;
	}

	@Transactional
	public ReservationResponse create(Long staffUserId, StaffCreateReservationRequest request) {
		ReservationRules.validateDateAndTime(request.reservationDate(), request.startTime());
		UserAccount staff = userAccountRepository.findById(staffUserId)
				.orElseThrow(() -> new IllegalStateException("Authenticated staff user not found"));

		UserAccount customer = null;
		if (request.customerId() != null) {
			customer = userAccountRepository.findById(request.customerId())
					.filter(account -> account.isEnabled() && account.getRole() == Role.CUSTOMER)
					.orElseThrow(() -> new ReservationActionException(
							HttpStatus.NOT_FOUND, "customer_not_found"));
		}

		Reservation reservation = new Reservation(
				customer,
				staff,
				request.partySize(),
				request.reservationDate(),
				request.startTime(),
				request.notes());
		if (request.tableIds() == null || request.tableIds().isEmpty()) {
			ReservationRules.autoAssignIfPossible(
					reservation, tableRepository, reservationTableRepository);
		} else {
			ReservationRules.assignTables(
					reservation,
					request.tableIds(),
					tableRepository,
					reservationTableRepository);
		}

		try {
			return ReservationResponse.from(reservationRepository.saveAndFlush(reservation));
		} catch (DataIntegrityViolationException ex) {
			throw new ReservationActionException(HttpStatus.CONFLICT, "table_overlap");
		}
	}

	@Transactional(readOnly = true)
	public PagedResponse<ReservationResponse> listReservations(
			int page,
			int size,
			ReservationStatus status) {
		Pageable pageable = CustomerReservationService.createPageable(page, size);
		Page<Reservation> reservations = status == null
				? reservationRepository.findAll(pageable)
				: reservationRepository.findByStatus(status, pageable);
		return PagedResponse.from(reservations.map(ReservationResponse::from));
	}

	@Transactional(readOnly = true)
	public ReservationResponse getReservation(Long reservationId) {
		return ReservationResponse.from(findOrThrow(reservationId));
	}

	@Transactional
	public ReservationResponse assignTables(Long reservationId, AssignTablesRequest request) {
		Reservation reservation = findOrThrow(reservationId);
		if (reservation.getStatus() != ReservationStatus.PENDING) {
			throw new ReservationActionException(HttpStatus.CONFLICT, "reservation_not_pending");
		}
		ReservationRules.assignTables(
				reservation,
				request.tableIds(),
				tableRepository,
				reservationTableRepository);
		try {
			return ReservationResponse.from(reservationRepository.saveAndFlush(reservation));
		} catch (DataIntegrityViolationException ex) {
			throw new ReservationActionException(HttpStatus.CONFLICT, "table_overlap");
		}
	}

	@Transactional
	public ReservationResponse confirm(Long reservationId) {
		Reservation reservation = findOrThrow(reservationId);
		if (reservation.getStatus() != ReservationStatus.PENDING) {
			throw new ReservationActionException(HttpStatus.CONFLICT, "reservation_not_pending");
		}
		ReservationRules.ensureAssignable(reservation);
		reservation.confirm();
		return ReservationResponse.from(reservationRepository.saveAndFlush(reservation));
	}

	@Transactional
	public ReservationResponse cancel(Long reservationId) {
		Reservation reservation = findOrThrow(reservationId);
		if (reservation.getStatus() == ReservationStatus.CANCELLED) {
			throw new ReservationActionException(HttpStatus.CONFLICT, "reservation_already_cancelled");
		}
		reservation.cancel();
		return ReservationResponse.from(reservationRepository.saveAndFlush(reservation));
	}

	private Reservation findOrThrow(Long reservationId) {
		return reservationRepository.findWithDetailsById(reservationId)
				.orElseThrow(() -> new ReservationActionException(
						HttpStatus.NOT_FOUND, "reservation_not_found"));
	}
}
