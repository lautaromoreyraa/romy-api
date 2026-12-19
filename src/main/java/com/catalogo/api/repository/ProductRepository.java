package com.catalogo.api.repository;

import com.catalogo.api.domain.Product;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @Query("""
            SELECT DISTINCT p FROM Product p
            LEFT JOIN FETCH p.variants
            WHERE p.active = true
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
            ORDER BY p.displayOrder
            """)
    List<Product> findActiveWithVariants(@Param("categoryId") Long categoryId);

    @Query("""
            SELECT DISTINCT p FROM Product p
            LEFT JOIN FETCH p.variants
            WHERE p.active = true AND p.id = :id
            """)
    Optional<Product> findActiveByIdWithVariants(@Param("id") Long id);

    boolean existsByCategoryId(Long categoryId);

    List<Product> findByCodeIsNotNull();

    List<Product> findByCostoIsNotNull();

    List<Product> findByProveedorIdAndCodeIn(Long proveedorId, Collection<String> codes);

    List<Product> findByProveedorIdAndCodeIsNotNull(Long proveedorId);

    @EntityGraph(attributePaths = "proveedor")
    Optional<Product> findByProveedorIdAndCodeIgnoreCase(@Param("proveedorId") Long proveedorId, @Param("code") String code);

    @Query("""
            SELECT DISTINCT p FROM Product p
            LEFT JOIN FETCH p.variants
            LEFT JOIN FETCH p.proveedor
            ORDER BY p.displayOrder
            """)
    List<Product> findAllWithVariantsForAdmin();

    @Query("""
            SELECT DISTINCT p FROM Product p
            LEFT JOIN FETCH p.variants
            WHERE p.id = :id
            """)
    Optional<Product> findByIdWithVariants(@Param("id") Long id);

    @Query("SELECT COALESCE(MAX(p.displayOrder), -1) FROM Product p WHERE p.category.id = :categoryId")
    int findMaxDisplayOrderByCategoryId(@Param("categoryId") Long categoryId);

    @Transactional
    @Modifying
    @Query("UPDATE Product p SET p.imageUrl = :url WHERE p.id = :id AND (p.imageUrl IS NULL OR p.imageUrl = '')")
    int guardarImagenSiFalta(@Param("id") Long id, @Param("url") String url);
}
