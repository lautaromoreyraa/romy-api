package com.catalogo.api.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * Unlike the public ProductResponse (only active products with only active
 * variants), this carries everything -- active flag, displayOrder, and
 * inactive variants -- so the admin panel can list and edit everything,
 * not just what customers currently see.
 */
public record AdminProductResponse(
        Long id,
        String name,
        String description,
        String imageUrl,
        BigDecimal price,
        Long categoryId,
        Boolean active,
        Integer displayOrder,
        List<AdminProductVariantResponse> variants) {
}
