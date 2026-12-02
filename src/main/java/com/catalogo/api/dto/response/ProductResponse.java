package com.catalogo.api.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record ProductResponse(
        Long id,
        String code,
        String name,
        String description,
        String imageUrl,
        BigDecimal price,
        Long categoryId,
        List<ProductVariantResponse> variants,
        boolean sinStock) {
}
