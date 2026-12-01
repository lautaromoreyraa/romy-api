package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

/**
 * Every constraint here exists because a malformed value would silently
 * break something downstream, not because "more validation is better":
 * - whatsappNumber: a bad value breaks every WhatsApp checkout link (Fase
 *   2) with no visible error to anyone until a customer complains.
 * - currency: shape-checked so a typo becomes a 400 here, not a currency
 *   the Intl API can't format.
 *
 * <p>No primaryColor/welcomeText here on purpose: the storefront's brand
 * color is now a fixed template value (frontend CSS), not per-business
 * config, and the welcome subtitle was dropped entirely.
 */
public record BusinessConfigUpdateRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) @URL String logoUrl,
        @NotBlank @Pattern(regexp = "^[0-9]{8,15}$", message = "must be digits only, international format (e.g. 5493624123456)")
        String whatsappNumber,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be a 3-letter ISO 4217 code, e.g. ARS")
        String currency) {
}
