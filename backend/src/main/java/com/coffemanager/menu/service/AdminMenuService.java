package com.coffemanager.menu.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.coffemanager.common.PagedResponse;
import com.coffemanager.menu.domain.MenuCategory;
import com.coffemanager.menu.domain.MenuItem;
import com.coffemanager.menu.dto.AdminMenuItemResponse;
import com.coffemanager.menu.dto.UpdateMenuStockRequest;
import com.coffemanager.menu.dto.UpsertMenuItemRequest;
import com.coffemanager.menu.exception.MenuActionException;
import com.coffemanager.menu.repository.MenuItemRepository;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminMenuService {

	private final MenuItemRepository menuItemRepository;

	public AdminMenuService(MenuItemRepository menuItemRepository) {
		this.menuItemRepository = menuItemRepository;
	}

	@Transactional(readOnly = true)
	public PagedResponse<AdminMenuItemResponse> listAll(int page, int size, MenuCategory category) {
		Pageable pageable = PublicMenuService.createMenuPageable(page, size);
		Page<MenuItem> items = category == null
				? menuItemRepository.findAll(pageable)
				: menuItemRepository.findByCategory(category, pageable);
		return PagedResponse.from(items.map(AdminMenuItemResponse::from));
	}

	@Transactional(readOnly = true)
	public AdminMenuItemResponse getById(Long id) {
		return AdminMenuItemResponse.from(findOrThrow(id));
	}

	@Transactional
	public AdminMenuItemResponse create(UpsertMenuItemRequest request) {
		ensureUniqueName(request.name(), null);
		MenuItem item = new MenuItem(
				request.name(),
				request.description(),
				request.category(),
				request.priceTnd(),
				request.stockQuantity(),
				request.available());
		return saveAndMap(item);
	}

	@Transactional
	public AdminMenuItemResponse update(Long id, UpsertMenuItemRequest request) {
		MenuItem item = findOrThrow(id);
		ensureUniqueName(request.name(), id);
		item.setName(request.name());
		item.setDescription(request.description());
		item.setCategory(request.category());
		item.setPriceTnd(request.priceTnd());
		item.setStockQuantity(request.stockQuantity());
		item.setAvailable(request.available());
		return saveAndMap(item);
	}

	@Transactional
	public AdminMenuItemResponse updateStock(Long id, UpdateMenuStockRequest request) {
		MenuItem item = findOrThrow(id);
		item.setStockQuantity(request.stockQuantity());
		return AdminMenuItemResponse.from(item);
	}

	@Transactional
	public void disable(Long id) {
		MenuItem item = findOrThrow(id);
		// Soft-disable rather than hard delete so future order history keeps intact references.
		item.setAvailable(false);
	}

	private MenuItem findOrThrow(Long id) {
		return menuItemRepository.findById(id)
				.orElseThrow(() -> new MenuActionException(HttpStatus.NOT_FOUND, "menu_item_not_found"));
	}

	private void ensureUniqueName(String name, Long excludeId) {
		menuItemRepository.findByNormalizedName(name)
				.filter(existing -> !existing.getId().equals(excludeId))
				.ifPresent(existing -> {
					throw new MenuActionException(HttpStatus.CONFLICT, "menu_item_already_exists");
				});
	}

	private AdminMenuItemResponse saveAndMap(MenuItem item) {
		try {
			return AdminMenuItemResponse.from(menuItemRepository.saveAndFlush(item));
		} catch (DataIntegrityViolationException ex) {
			throw new MenuActionException(HttpStatus.CONFLICT, "menu_item_already_exists");
		}
	}
}
