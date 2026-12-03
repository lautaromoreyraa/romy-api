package com.catalogo.api.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.hibernate.validator.constraints.URL;

public record BusinessConfigUpdateRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) @URL String logoUrl,
        @NotBlank @Pattern(regexp = "^[0-9]{8,15}$", message = "must be digits only, international format (e.g. 5493624123456)")
        String whatsappNumber,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be a 3-letter ISO 4217 code, e.g. ARS")
        String currency,
        @NotNull @DecimalMin("0") @DecimalMax("500") BigDecimal margenPorcentaje,
        @Size(max = 200) String direccion,
        @Size(max = 100) String localidad,
        @Size(max = 100) String provincia,
        @Size(max = 300) String horarios) {
}
