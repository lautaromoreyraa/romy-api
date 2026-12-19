package com.catalogo.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.hibernate.validator.constraints.URL;

public record ProductRequest(
        @Size(max = 50) String code,
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @Size(max = 500) @URL String imageUrl,
        @NotNull @PositiveOrZero BigDecimal price,
        @NotNull Long categoryId,
        @NotNull Boolean active,
        @Valid List<ProductVariantRequest> variants,
        Long proveedorId,
        Long version,
        Boolean sinStock) {

    public ProductRequest(String code, String name, String description, String imageUrl, BigDecimal price,
            Long categoryId, Boolean active, List<ProductVariantRequest> variants, Boolean sinStock) {
        this(code, name, description, imageUrl, price, categoryId, active, variants, null, null, sinStock);
    }

    public ProductRequest {
        if (variants == null) {
            variants = List.of();
        }
    }
}
