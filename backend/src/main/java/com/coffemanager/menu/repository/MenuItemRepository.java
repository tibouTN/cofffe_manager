package com.coffemanager.menu.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.coffemanager.menu.domain.MenuCategory;
import com.coffemanager.menu.domain.MenuItem;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {

	Page<MenuItem> findByAvailableTrue(Pageable pageable);

	Page<MenuItem> findByAvailableTrueAndCategory(MenuCategory category, Pageable pageable);

	Page<MenuItem> findByCategory(MenuCategory category, Pageable pageable);

	Optional<MenuItem> findByIdAndAvailableTrue(Long id);

	@Query("SELECT m FROM MenuItem m WHERE LOWER(TRIM(m.name)) = LOWER(TRIM(:name))")
	Optional<MenuItem> findByNormalizedName(@Param("name") String name);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			UPDATE MenuItem m
			   SET m.stockQuantity = m.stockQuantity - :qty,
			       m.updatedAt = :now
			 WHERE m.id = :id
			   AND m.available = true
			   AND m.stockQuantity >= :qty
			""")
	int decrementStockIfAvailable(
			@Param("id") Long id,
			@Param("qty") int qty,
			@Param("now") Instant now);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			UPDATE MenuItem m
			   SET m.stockQuantity = m.stockQuantity + :qty,
			       m.updatedAt = :now
			 WHERE m.id = :id
			""")
	int restoreStock(
			@Param("id") Long id,
			@Param("qty") int qty,
			@Param("now") Instant now);
}
