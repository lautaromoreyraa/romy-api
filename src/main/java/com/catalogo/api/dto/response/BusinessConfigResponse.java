package com.catalogo.api.dto.response;

/**
 * Public-facing shape of the business config. Never expose the JPA entity
 * directly -- this keeps the API contract stable even if the entity changes.
 */
public record BusinessConfigResponse(
        String name,
        String logoUrl,
        String whatsappNumber,
        String currency) {
}
