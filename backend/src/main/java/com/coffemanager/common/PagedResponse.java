package com.coffemanager.common;

import java.util.List;

import org.springframework.data.domain.Page;

public record PagedResponse<T>(
		List<T> items,
		int page,
		int size,
		long totalElements,
		int totalPages) {

	public static final int MAX_PAGE_SIZE = 50;

	public static <T> PagedResponse<T> from(Page<T> page) {
		return new PagedResponse<>(
				page.getContent(),
				page.getNumber(),
				page.getSize(),
				page.getTotalElements(),
				page.getTotalPages());
	}
}
