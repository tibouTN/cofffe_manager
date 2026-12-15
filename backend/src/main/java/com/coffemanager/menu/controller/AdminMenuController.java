package com.coffemanager.menu.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.common.PagedResponse;
import com.coffemanager.menu.domain.MenuCategory;
import com.coffemanager.menu.dto.AdminMenuItemResponse;
import com.coffemanager.menu.dto.UpdateMenuStockRequest;
import com.coffemanager.menu.dto.UpsertMenuItemRequest;
import com.coffemanager.menu.service.AdminMenuService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/admin/menu")
public class AdminMenuController {

	private final AdminMenuService adminMenuService;

	public AdminMenuController(AdminMenuService adminMenuService) {
		this.adminMenuService = adminMenuService;
	}

	@GetMapping
	public PagedResponse<AdminMenuItemResponse> listAll(
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(PagedResponse.MAX_PAGE_SIZE) int size,
			@RequestParam(required = false) MenuCategory category) {
		return adminMenuService.listAll(page, size, category);
	}

	@GetMapping("/{id}")
	public AdminMenuItemResponse getById(@PathVariable Long id) {
		return adminMenuService.getById(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public AdminMenuItemResponse create(@Valid @RequestBody UpsertMenuItemRequest request) {
		return adminMenuService.create(request);
	}

	@PutMapping("/{id}")
	public AdminMenuItemResponse update(
			@PathVariable Long id,
			@Valid @RequestBody UpsertMenuItemRequest request) {
		return adminMenuService.update(id, request);
	}

	@PatchMapping("/{id}/stock")
	public AdminMenuItemResponse updateStock(
			@PathVariable Long id,
			@Valid @RequestBody UpdateMenuStockRequest request) {
		return adminMenuService.updateStock(id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void disable(@PathVariable Long id) {
		adminMenuService.disable(id);
	}
}
