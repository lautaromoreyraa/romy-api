package com.catalogo.api.repository;

import com.catalogo.api.entity.Product;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {

    /**
     * LEFT JOIN FETCH pulls every variant of every matching product in a
     * single round trip (avoids N+1). DISTINCT collapses the row-per-variant
     * duplication back to one row per product at the JPA level -- required
     * here because a product with 2+ variants would otherwise come back
     * more than once. {@code categoryId} is optional: pass null to fetch
     * every active product.
     */
    @Query("""
            SELECT DISTINCT p FROM Product p
            LEFT JOIN FETCH p.variants
            WHERE p.active = true
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
            ORDER BY p.displayOrder
            """)
    List<Product> findActiveWithVariants(@Param("categoryId") Long categoryId);

    /**
     * Same DISTINCT reasoning as above, but for a single id -- without it,
     * a product with 2+ variants makes this throw
     * IncorrectResultSizeDataAccessException instead of returning it once.
     */
    @Query("""
            SELECT DISTINCT p FROM Product p
            LEFT JOIN FETCH p.variants
            WHERE p.active = true AND p.id = :id
            """)
    Optional<Product> findActiveByIdWithVariants(@Param("id") Long id);

    /**
     * Used before deleting a category: the FK from product to category has
     * no ON DELETE CASCADE (deliberately -- see V3 migration), so a
     * category with products, active OR inactive, would otherwise fail the
     * delete at the database level with a raw constraint violation instead
     * of a clean 409. Deliberately not filtered to active = true.
     */
    boolean existsByCategoryId(Long categoryId);

    /**
     * Admin listing: unlike findActiveWithVariants, no active filter at
     * either level -- the admin needs to see (and re-activate) disabled
     * products and variants, not just what customers currently see.
     */
    @Query("""
            SELECT DISTINCT p FROM Product p
            LEFT JOIN FETCH p.variants
            ORDER BY p.displayOrder
            """)
    List<Product> findAllWithVariantsForAdmin();

    /**
     * Used by create/update: no active filter (an admin editing a product
     * they just deactivated shouldn't get a 404), and DISTINCT for the same
     * row-per-variant reason as findActiveByIdWithVariants.
     */
    @Query("""
            SELECT DISTINCT p FROM Product p
            LEFT JOIN FETCH p.variants
            WHERE p.id = :id
            """)
    Optional<Product> findByIdWithVariants(@Param("id") Long id);

    // -1 when the category has no products yet, so "next order" is always
    // maxOrder + 1 with no special-casing at the call site. Scoped per
    // category (not global) because that's the unit CatalogPage sorts
    // within -- a new pizza should append after the last pizza, regardless
    // of how many drinks exist.
    @Query("SELECT COALESCE(MAX(p.displayOrder), -1) FROM Product p WHERE p.category.id = :categoryId")
    int findMaxDisplayOrderByCategoryId(@Param("categoryId") Long categoryId);
}
