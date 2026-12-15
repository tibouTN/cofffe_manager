package com.coffemanager.menu.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.coffemanager.common.PagedResponse;
import com.coffemanager.menu.domain.MenuCategory;
import com.coffemanager.menu.domain.MenuItem;
import com.coffemanager.menu.dto.PublicMenuItemResponse;
import com.coffemanager.menu.exception.MenuActionException;
import com.coffemanager.menu.repository.MenuItemRepository;

@Service
public class PublicMenuService {

	private final MenuItemRepository menuItemRepository;

	public PublicMenuService(MenuItemRepository menuItemRepository) {
		this.menuItemRepository = menuItemRepository;
	}

	@Transactional(readOnly = true)
	public PagedResponse<PublicMenuItemResponse> listAvailable(int page, int size, MenuCategory category) {
		Pageable pageable = createMenuPageable(page, size);
		Page<MenuItem> items = category == null
				? menuItemRepository.findByAvailableTrue(pageable)
				: menuItemRepository.findByAvailableTrueAndCategory(category, pageable);
		return PagedResponse.from(items.map(PublicMenuItemResponse::from));
	}

	@Transactional(readOnly = true)
	public PublicMenuItemResponse getAvailableById(Long id) {
		MenuItem item = menuItemRepository.findByIdAndAvailableTrue(id)
				.orElseThrow(() -> new MenuActionException(HttpStatus.NOT_FOUND, "menu_item_not_found"));
		return PublicMenuItemResponse.from(item);
	}

	static Pageable createMenuPageable(int page, int size) {
		if (page < 0 || size < 1 || size > PagedResponse.MAX_PAGE_SIZE) {
			throw new MenuActionException(HttpStatus.BAD_REQUEST, "invalid_pagination");
		}
		return PageRequest.of(page, size, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));
	}
}
