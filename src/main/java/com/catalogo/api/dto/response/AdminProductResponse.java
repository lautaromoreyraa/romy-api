package com.catalogo.api.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record AdminProductResponse(
        Long id,
        String code,
        String name,
        String description,
        String imageUrl,
        BigDecimal price,
        Long categoryId,
        Boolean active,
        Integer displayOrder,
        List<AdminProductVariantResponse> variants,
        Long proveedorId,
        String proveedorNombre,
        Long version,
        BigDecimal costo,
        boolean precioEditadoAMano,
        boolean sinStock) {

    public AdminProductResponse(Long id, String code, String name, String description, String imageUrl,
            BigDecimal price, Long categoryId, Boolean active, Integer displayOrder,
            List<AdminProductVariantResponse> variants, boolean sinStock) {
        this(id, code, name, description, imageUrl, price, categoryId, active, displayOrder, variants,
                null, null, null, null, false, sinStock);
    }
}
