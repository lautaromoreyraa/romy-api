package com.catalogo.api.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * {@code price} is the base price. {@code variants} are optional additive
 * add-ons -- the frontend computes the sellable total as
 * {@code price + sum(selected variant prices)}; there's no separate
 * "total" field here, one source of truth instead of the backend and
 * frontend each computing it.
 */
public record ProductResponse(
        Long id,
        String name,
        String description,
        String imageUrl,
        BigDecimal price,
        Long categoryId,
        List<ProductVariantResponse> variants) {
}
