package com.coffemanager.reservations.service;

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
import com.coffemanager.reservations.domain.Reservation;
import com.coffemanager.reservations.domain.ReservationStatus;
import com.coffemanager.reservations.dto.CreateReservationRequest;
import com.coffemanager.reservations.dto.ReservationResponse;
import com.coffemanager.reservations.exception.ReservationActionException;
import com.coffemanager.reservations.repository.ReservationRepository;
import com.coffemanager.reservations.repository.ReservationTableRepository;
import com.coffemanager.reservations.repository.TableRepository;

@Service
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerReservationService {

	private final ReservationRepository reservationRepository;
	private final ReservationTableRepository reservationTableRepository;
	private final TableRepository tableRepository;
	private final UserAccountRepository userAccountRepository;

	public CustomerReservationService(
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
	public ReservationResponse create(Long customerId, CreateReservationRequest request) {
		ReservationRules.validateDateAndTime(request.reservationDate(), request.startTime());
		UserAccount customer = userAccountRepository.findById(customerId)
				.filter(account -> account.isEnabled() && account.getRole() == Role.CUSTOMER)
				.orElseThrow(() -> new IllegalStateException("Authenticated customer not found"));
		Reservation reservation = new Reservation(
				customer,
				customer,
				request.partySize(),
				request.reservationDate(),
				request.startTime(),
				request.notes());
		ReservationRules.autoAssignIfPossible(
				reservation, tableRepository, reservationTableRepository);
		return ReservationResponse.from(reservationRepository.saveAndFlush(reservation));
	}

	@Transactional(readOnly = true)
	public PagedResponse<ReservationResponse> listMyReservations(
			Long customerId,
			int page,
			int size) {
		Pageable pageable = createPageable(page, size);
		Page<Reservation> reservations = reservationRepository.findByCustomerId(customerId, pageable);
		return PagedResponse.from(reservations.map(ReservationResponse::from));
	}

	@Transactional(readOnly = true)
	public ReservationResponse getMyReservation(Long reservationId, Long customerId) {
		Reservation reservation = reservationRepository.findByIdAndCustomerId(reservationId, customerId)
				.orElseThrow(() -> new ReservationActionException(
						HttpStatus.NOT_FOUND, "reservation_not_found"));
		return ReservationResponse.from(reservation);
	}

	@Transactional
	public ReservationResponse cancel(Long reservationId, Long customerId) {
		Reservation reservation = reservationRepository.findByIdAndCustomerId(reservationId, customerId)
				.orElseThrow(() -> new ReservationActionException(
						HttpStatus.NOT_FOUND, "reservation_not_found"));
		if (reservation.getStatus() == ReservationStatus.CANCELLED) {
			throw new ReservationActionException(HttpStatus.CONFLICT, "reservation_already_cancelled");
		}
		reservation.cancel();
		return ReservationResponse.from(reservationRepository.saveAndFlush(reservation));
	}

	static Pageable createPageable(int page, int size) {
		if (page < 0 || size < 1 || size > PagedResponse.MAX_PAGE_SIZE) {
			throw new ReservationActionException(HttpStatus.BAD_REQUEST, "invalid_pagination");
		}
		return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
	}
}
