package com.catalogo.api.dto.response;

import java.math.BigDecimal;

public record ProductVariantResponse(Long id, String name, BigDecimal price) {
}
