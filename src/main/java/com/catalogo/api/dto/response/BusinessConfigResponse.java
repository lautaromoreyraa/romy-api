package com.catalogo.api.dto.response;

public record BusinessConfigResponse(
        String name,
        String logoUrl,
        String whatsappNumber,
        String currency,
        String direccion) {
}
