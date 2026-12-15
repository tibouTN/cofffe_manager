package com.coffemanager.menu.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

import com.coffemanager.common.TextNormalizer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "menu_items")
public class MenuItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String name;

	@Column
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private MenuCategory category;

	@Column(name = "price_tnd", nullable = false, precision = 12, scale = 3)
	private BigDecimal priceTnd;

	@Column(name = "stock_quantity", nullable = false)
	private int stockQuantity;

	@Column(nullable = false)
	private boolean available = true;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected MenuItem() {
	}

	public MenuItem(
			String name,
			String description,
			MenuCategory category,
			BigDecimal priceTnd,
			int stockQuantity,
			boolean available) {
		this.name = normalizeName(name);
		this.description = TextNormalizer.trimToNull(description);
		this.category = category;
		this.priceTnd = normalizePrice(priceTnd);
		this.stockQuantity = stockQuantity;
		this.available = available;
	}

	public static BigDecimal normalizePrice(BigDecimal price) {
		return price.setScale(3, RoundingMode.UNNECESSARY);
	}

	public static String normalizeName(String rawName) {
		return rawName == null ? null : rawName.trim();
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.name = normalizeName(this.name);
		this.priceTnd = normalizePrice(this.priceTnd);
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.name = normalizeName(this.name);
		this.priceTnd = normalizePrice(this.priceTnd);
		this.updatedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = normalizeName(name);
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = TextNormalizer.trimToNull(description);
	}

	public MenuCategory getCategory() {
		return category;
	}

	public void setCategory(MenuCategory category) {
		this.category = category;
	}

	public BigDecimal getPriceTnd() {
		return priceTnd;
	}

	public void setPriceTnd(BigDecimal priceTnd) {
		this.priceTnd = normalizePrice(priceTnd);
	}

	public int getStockQuantity() {
		return stockQuantity;
	}

	public void setStockQuantity(int stockQuantity) {
		this.stockQuantity = stockQuantity;
	}

	public boolean isAvailable() {
		return available;
	}

	public void setAvailable(boolean available) {
		this.available = available;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
