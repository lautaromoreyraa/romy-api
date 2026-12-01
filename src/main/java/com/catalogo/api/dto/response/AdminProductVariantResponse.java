package com.catalogo.api.dto.response;

import java.math.BigDecimal;

public record AdminProductVariantResponse(Long id, String name, BigDecimal price, Boolean active) {
}
