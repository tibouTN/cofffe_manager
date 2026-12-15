package com.coffemanager.orders.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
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
import jakarta.persistence.Table;

@Entity
@Table(name = "orders")
public class CoffeeOrder {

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
	private OrderStatus status;

	@Column(nullable = false)
	private boolean paid;

	@Column(name = "paid_at")
	private Instant paidAt;

	@Column(name = "subtotal_tnd", nullable = false, precision = 12, scale = 3)
	private BigDecimal subtotalTnd;

	@Column(name = "tax_tnd", nullable = false, precision = 12, scale = 3)
	private BigDecimal taxTnd;

	@Column(name = "total_tnd", nullable = false, precision = 12, scale = 3)
	private BigDecimal totalTnd;

	@Column
	private String notes;

	@OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id ASC")
	@BatchSize(size = 50)
	private List<OrderItem> items = new ArrayList<>();

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected CoffeeOrder() {
	}

	public CoffeeOrder(
			UserAccount customer,
			UserAccount createdBy,
			BigDecimal subtotalTnd,
			BigDecimal taxTnd,
			String notes) {
		this.customer = customer;
		this.createdBy = createdBy;
		this.status = OrderStatus.PENDING;
		this.paid = false;
		this.subtotalTnd = subtotalTnd.setScale(3, RoundingMode.UNNECESSARY);
		this.taxTnd = taxTnd.setScale(3, RoundingMode.UNNECESSARY);
		this.totalTnd = this.subtotalTnd.add(this.taxTnd).setScale(3, RoundingMode.UNNECESSARY);
		this.notes = TextNormalizer.trimToNull(notes);
	}

	public void addItem(OrderItem item) {
		item.assignOrder(this);
		this.items.add(item);
	}

	public void markPaid(Instant now) {
		this.paid = true;
		this.paidAt = now;
	}

	public void setStatus(OrderStatus status) {
		this.status = status;
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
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

	public OrderStatus getStatus() {
		return status;
	}

	public boolean isPaid() {
		return paid;
	}

	public Instant getPaidAt() {
		return paidAt;
	}

	public BigDecimal getSubtotalTnd() {
		return subtotalTnd;
	}

	public BigDecimal getTaxTnd() {
		return taxTnd;
	}

	public BigDecimal getTotalTnd() {
		return totalTnd;
	}

	public String getNotes() {
		return notes;
	}

	public List<OrderItem> getItems() {
		return items;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
