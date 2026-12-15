package com.coffemanager.menu.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.common.PagedResponse;
import com.coffemanager.menu.domain.MenuCategory;
import com.coffemanager.menu.dto.PublicMenuItemResponse;
import com.coffemanager.menu.service.PublicMenuService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/menu")
public class MenuController {

	private final PublicMenuService publicMenuService;

	public MenuController(PublicMenuService publicMenuService) {
		this.publicMenuService = publicMenuService;
	}

	@GetMapping
	public PagedResponse<PublicMenuItemResponse> listAvailable(
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(PagedResponse.MAX_PAGE_SIZE) int size,
			@RequestParam(required = false) MenuCategory category) {
		return publicMenuService.listAvailable(page, size, category);
	}

	@GetMapping("/{id}")
	public PublicMenuItemResponse getAvailableById(@PathVariable Long id) {
		return publicMenuService.getAvailableById(id);
	}
}
