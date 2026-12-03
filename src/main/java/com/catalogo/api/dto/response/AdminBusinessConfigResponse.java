package com.catalogo.api.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record AdminBusinessConfigResponse(
        String name,
        String logoUrl,
        String whatsappNumber,
        String currency,
        BigDecimal margenPorcentaje,
        String direccion,
        String localidad,
        String provincia,
        String horarios,
        Instant preciosActualizadosEn) {
}
