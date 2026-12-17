package com.coffemanager.reservations.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.coffemanager.common.PagedResponse;
import com.coffemanager.reservations.dto.CreateTableRequest;
import com.coffemanager.reservations.dto.TableResponse;
import com.coffemanager.reservations.dto.UpdateTableSeatsRequest;
import com.coffemanager.reservations.service.AdminTableService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/admin/tables")
public class AdminTableController {

	private final AdminTableService adminTableService;

	public AdminTableController(AdminTableService adminTableService) {
		this.adminTableService = adminTableService;
	}

	@GetMapping
	public PagedResponse<TableResponse> list(
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(PagedResponse.MAX_PAGE_SIZE) int size) {
		return adminTableService.listTables(page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public TableResponse create(@Valid @RequestBody CreateTableRequest request) {
		return adminTableService.create(request);
	}

	@PatchMapping("/{id}/seats")
	public TableResponse updateSeats(
			@PathVariable Long id,
			@Valid @RequestBody UpdateTableSeatsRequest request) {
		return adminTableService.updateSeats(id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void remove(@PathVariable Long id) {
		adminTableService.remove(id);
	}
}
