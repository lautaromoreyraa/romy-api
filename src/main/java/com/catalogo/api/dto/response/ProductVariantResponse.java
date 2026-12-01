package com.catalogo.api.dto.response;

import java.math.BigDecimal;

/** {@code price} is an additive delta on top of the product's base price, not a standalone total. */
public record ProductVariantResponse(Long id, String name, BigDecimal price) {
}
