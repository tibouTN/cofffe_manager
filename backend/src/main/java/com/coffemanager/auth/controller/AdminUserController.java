package com.coffemanager.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.auth.domain.AuthenticatedUser;
import com.coffemanager.auth.dto.AdminUserResponse;
import com.coffemanager.auth.dto.CreateStaffUserRequest;
import com.coffemanager.auth.dto.UpdateUserStatusRequest;
import com.coffemanager.auth.service.AdminUserService;
import com.coffemanager.common.PagedResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

	private final AdminUserService adminUserService;

	public AdminUserController(AdminUserService adminUserService) {
		this.adminUserService = adminUserService;
	}

	@GetMapping
	public PagedResponse<AdminUserResponse> listUsers(
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(PagedResponse.MAX_PAGE_SIZE) int size) {
		return adminUserService.listUsers(page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public AdminUserResponse createStaffUser(@Valid @RequestBody CreateStaffUserRequest request) {
		return adminUserService.createStaffUser(request);
	}

	@PatchMapping("/{id}/status")
	public AdminUserResponse updateUserStatus(
			@PathVariable Long id,
			@AuthenticationPrincipal AuthenticatedUser actor,
			@Valid @RequestBody UpdateUserStatusRequest request) {
		return adminUserService.updateUserStatus(id, actor.getId(), request);
	}
}
