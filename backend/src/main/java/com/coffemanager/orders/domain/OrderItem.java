package com.coffemanager.orders.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.coffemanager.menu.domain.MenuItem;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "order_items")
public class OrderItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "order_id", nullable = false, updatable = false)
	private CoffeeOrder order;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "menu_item_id", nullable = false, updatable = false)
	private MenuItem menuItem;

	@Column(name = "item_name", nullable = false, updatable = false)
	private String itemName;

	@Column(name = "unit_price_tnd", nullable = false, precision = 12, scale = 3, updatable = false)
	private BigDecimal unitPriceTnd;

	@Column(nullable = false, updatable = false)
	private int quantity;

	@Column(name = "line_total_tnd", nullable = false, precision = 12, scale = 3, updatable = false)
	private BigDecimal lineTotalTnd;

	protected OrderItem() {
	}

	public OrderItem(MenuItem menuItem, int quantity) {
		this.menuItem = menuItem;
		this.itemName = menuItem.getName();
		this.unitPriceTnd = menuItem.getPriceTnd().setScale(3, RoundingMode.UNNECESSARY);
		this.quantity = quantity;
		this.lineTotalTnd = this.unitPriceTnd
				.multiply(BigDecimal.valueOf(quantity))
				.setScale(3, RoundingMode.UNNECESSARY);
	}

	void assignOrder(CoffeeOrder order) {
		this.order = order;
	}

	public Long getId() {
		return id;
	}

	public MenuItem getMenuItem() {
		return menuItem;
	}

	public String getItemName() {
		return itemName;
	}

	public BigDecimal getUnitPriceTnd() {
		return unitPriceTnd;
	}

	public int getQuantity() {
		return quantity;
	}

	public BigDecimal getLineTotalTnd() {
		return lineTotalTnd;
	}
}
