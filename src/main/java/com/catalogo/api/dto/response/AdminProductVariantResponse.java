package com.catalogo.api.dto.response;

import java.math.BigDecimal;

/** Unlike the public ProductVariantResponse, carries `active` too -- the admin needs to see disabled variants. */
public record AdminProductVariantResponse(Long id, String name, BigDecimal price, Boolean active) {
}
