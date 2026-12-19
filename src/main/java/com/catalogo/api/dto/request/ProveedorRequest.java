package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

public record ProveedorRequest(
        @NotBlank @Size(max = 120) String nombre,
        @Size(max = 500) @URL @Pattern(regexp = "https://.+") String urlDePlanilla,
        @Size(max = 500) @URL @Pattern(regexp = "https://.+") String urlDeFotos) {
}
