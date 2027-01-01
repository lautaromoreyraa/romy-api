package com.catalogo.api.dto.response;

public record FirmaDeSubidaResponse(
        String cloudName,
        String apiKey,
        long timestamp,
        String carpeta,
        String formatosPermitidos,
        String firma) {
}
