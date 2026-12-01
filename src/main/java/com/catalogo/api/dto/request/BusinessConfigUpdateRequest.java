package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

public record BusinessConfigUpdateRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) @URL String logoUrl,
        @NotBlank @Pattern(regexp = "^[0-9]{8,15}$", message = "must be digits only, international format (e.g. 5493624123456)")
        String whatsappNumber,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be a 3-letter ISO 4217 code, e.g. ARS")
        String currency) {
}
