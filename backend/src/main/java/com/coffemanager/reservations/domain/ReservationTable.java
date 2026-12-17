package com.coffemanager.reservations.domain;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
@jakarta.persistence.Table(name = "reservation_tables")
public class ReservationTable {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "reservation_id", nullable = false, updatable = false)
	private Reservation reservation;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "table_id", nullable = false, updatable = false)
	private com.coffemanager.reservations.domain.Table table;

	@Column(name = "reservation_date", nullable = false, updatable = false)
	private LocalDate reservationDate;

	@Column(name = "start_time", nullable = false, updatable = false)
	private LocalTime startTime;

	@Column(name = "end_time", nullable = false, updatable = false)
	private LocalTime endTime;

	@Column(name = "is_cancelled", nullable = false)
	private boolean cancelled;

	protected ReservationTable() {
	}

	public ReservationTable(
			Reservation reservation,
			com.coffemanager.reservations.domain.Table table) {
		this.reservation = reservation;
		this.table = table;
		this.reservationDate = reservation.getReservationDate();
		this.startTime = reservation.getStartTime();
		this.endTime = reservation.getEndTime();
		this.cancelled = false;
	}

	void cancel() {
		this.cancelled = true;
	}

	public Long getId() {
		return id;
	}

	public Reservation getReservation() {
		return reservation;
	}

	public com.coffemanager.reservations.domain.Table getTable() {
		return table;
	}

	public LocalDate getReservationDate() {
		return reservationDate;
	}

	public LocalTime getStartTime() {
		return startTime;
	}

	public LocalTime getEndTime() {
		return endTime;
	}

	public boolean isCancelled() {
		return cancelled;
	}
}
