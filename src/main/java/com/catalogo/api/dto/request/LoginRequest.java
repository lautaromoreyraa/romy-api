package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank String username,
        @NotBlank String password,
        @NotBlank @Size(max = 2048) String turnstileToken,
        Boolean recordar) {

    public boolean recordarDispositivo() {
        return Boolean.TRUE.equals(recordar);
    }
}
