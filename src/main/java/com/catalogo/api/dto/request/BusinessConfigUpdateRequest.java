package com.catalogo.api.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

public record BusinessConfigUpdateRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank") @Size(max = 120) String name,
        @Size(max = 500) @URL String logoUrl,
        @Pattern(regexp = "^[0-9]{8,15}$", message = "must be digits only, international format (e.g. 5493624123456)")
        String whatsappNumber,
        @Size(max = 200) String direccion,
        @Size(max = 100) String localidad,
        @Size(max = 100) String provincia,
        @Size(max = 300) String horarios) {
}
