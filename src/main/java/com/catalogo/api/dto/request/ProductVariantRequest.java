package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ProductVariantRequest(
        Long id,
        @NotBlank @Size(max = 100) String name,
        @NotNull @Positive BigDecimal price,
        @NotNull Boolean active) {
}
