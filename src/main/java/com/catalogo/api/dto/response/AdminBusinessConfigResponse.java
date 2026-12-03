package com.catalogo.api.dto.response;

import java.math.BigDecimal;

public record AdminBusinessConfigResponse(
        String name,
        String logoUrl,
        String whatsappNumber,
        String currency,
        BigDecimal margenPorcentaje,
        String direccion) {
}
