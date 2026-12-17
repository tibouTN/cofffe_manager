package com.coffemanager.reservations.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.BatchSize;

import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.common.TextNormalizer;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

@Entity
@jakarta.persistence.Table(name = "reservations")
public class Reservation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "customer_id")
	private UserAccount customer;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "created_by_id", nullable = false, updatable = false)
	private UserAccount createdBy;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ReservationStatus status;

	@Column(name = "party_size", nullable = false)
	private int partySize;

	@Column(name = "reservation_date", nullable = false)
	private LocalDate reservationDate;

	@Column(name = "start_time", nullable = false)
	private LocalTime startTime;

	@Column(name = "end_time", nullable = false)
	private LocalTime endTime;

	@Column
	private String notes;

	@OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id ASC")
	@BatchSize(size = 50)
	private List<ReservationTable> tables = new ArrayList<>();

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Reservation() {
	}

	public Reservation(
			UserAccount customer,
			UserAccount createdBy,
			int partySize,
			LocalDate reservationDate,
			LocalTime startTime,
			String notes) {
		this.customer = customer;
		this.createdBy = createdBy;
		this.status = ReservationStatus.PENDING;
		this.partySize = partySize;
		this.reservationDate = reservationDate;
		this.startTime = startTime;
		this.endTime = startTime.plusHours(1);
		this.notes = TextNormalizer.trimToNull(notes);
	}

	public void addTable(com.coffemanager.reservations.domain.Table table) {
		ReservationTable assignment = new ReservationTable(this, table);
		this.tables.add(assignment);
	}

	public void replaceTables(List<com.coffemanager.reservations.domain.Table> tables) {
		this.tables.clear();
		tables.forEach(this::addTable);
	}

	public void confirm() {
		this.status = ReservationStatus.CONFIRMED;
	}

	public void cancel() {
		this.status = ReservationStatus.CANCELLED;
		this.tables.forEach(ReservationTable::cancel);
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.endTime = this.startTime.plusHours(1);
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public UserAccount getCustomer() {
		return customer;
	}

	public UserAccount getCreatedBy() {
		return createdBy;
	}

	public ReservationStatus getStatus() {
		return status;
	}

	public int getPartySize() {
		return partySize;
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

	public String getNotes() {
		return notes;
	}

	public List<ReservationTable> getTables() {
		return tables;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
