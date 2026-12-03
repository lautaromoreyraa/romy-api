package com.catalogo.api.dto.response;

import java.time.Instant;

public record BusinessConfigResponse(
        String name,
        String logoUrl,
        String whatsappNumber,
        String currency,
        String direccion,
        String localidad,
        String provincia,
        String horarios,
        Instant preciosActualizadosEn) {
}
